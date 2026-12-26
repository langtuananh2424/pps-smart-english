package com.pps.smartenglish.auth.controller;

import com.pps.smartenglish.shared.security.AuthenticatedApi;
import com.pps.smartenglish.auth.dto.AuthResponse;
import com.pps.smartenglish.auth.dto.ChangePasswordRequest;
import com.pps.smartenglish.auth.dto.DeleteAccountRequest;
import com.pps.smartenglish.auth.dto.ForgotPasswordRequest;
import com.pps.smartenglish.auth.dto.GoogleLoginRequest;
import com.pps.smartenglish.auth.dto.LoginRequest;
import com.pps.smartenglish.auth.dto.RefreshRequest;
import com.pps.smartenglish.auth.dto.RegisterRequest;
import com.pps.smartenglish.auth.dto.ResetPasswordRequest;
import com.pps.smartenglish.auth.dto.SessionResponse;
import com.pps.smartenglish.auth.dto.SetupDtos.CompleteInvite;
import com.pps.smartenglish.auth.dto.SetupDtos.CompleteSetup;
import com.pps.smartenglish.auth.dto.SetupDtos.InviteInfo;
import com.pps.smartenglish.auth.dto.SetupDtos.SetupInfo;
import com.pps.smartenglish.auth.dto.TokenRequest;
import com.pps.smartenglish.auth.service.AccountDeletionService;
import com.pps.smartenglish.auth.service.AccountRecoveryService;
import com.pps.smartenglish.auth.service.AccountSetupService;
import com.pps.smartenglish.auth.service.AuthService;
import com.pps.smartenglish.auth.service.OAuthService;
import com.pps.smartenglish.auth.service.PasswordChangeService;
import com.pps.smartenglish.auth.service.SessionService;
import com.pps.smartenglish.shared.security.CurrentUser;
import com.pps.smartenglish.shared.web.ClientIp;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

import java.util.List;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
class AuthController {

    private final AuthService auth;
    private final OAuthService oauth;
    private final SessionService sessions;
    private final AccountRecoveryService recovery;
    private final AccountSetupService setup;
    private final PasswordChangeService passwords;
    private final AccountDeletionService deletion;

    AuthController(AuthService auth, OAuthService oauth, SessionService sessions, AccountRecoveryService recovery,
                   AccountSetupService setup, PasswordChangeService passwords, AccountDeletionService deletion) {
        this.passwords = passwords;
        this.deletion = deletion;
        this.auth = auth;
        this.oauth = oauth;
        this.sessions = sessions;
        this.recovery = recovery;
        this.setup = setup;
    }

    @PostMapping("/register")
    ResponseEntity<AuthResponse> register(@Valid @RequestBody RegisterRequest req, HttpServletRequest http) {
        return RefreshCookies.session(HttpStatus.CREATED, auth.register(req, ClientIp.of(http), deviceLabel(http)), http);
    }

    @PostMapping("/login")
    ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest req, HttpServletRequest http) {
        return RefreshCookies.session(HttpStatus.OK, auth.login(req, ClientIp.of(http), deviceLabel(http)), http);
    }

    @PostMapping("/oauth/google")
    ResponseEntity<AuthResponse> google(@Valid @RequestBody GoogleLoginRequest req, HttpServletRequest http) {
        return RefreshCookies.session(HttpStatus.OK, oauth.login("GOOGLE", req.idToken(), req.consent(), deviceLabel(http)), http);
    }

    @PostMapping("/refresh")
    ResponseEntity<AuthResponse> refresh(@CookieValue(name = RefreshCookies.NAME, required = false) String cookie,
                                         @Valid @RequestBody(required = false) RefreshRequest body, HttpServletRequest http) {
        return RefreshCookies.session(HttpStatus.OK, sessions.refresh(tokenOf(cookie, body), deviceLabel(http)), http);
    }

    @PostMapping("/logout")
    ResponseEntity<Void> logout(@CookieValue(name = RefreshCookies.NAME, required = false) String cookie,
                                @Valid @RequestBody(required = false) RefreshRequest body) {
        sessions.logout(tokenOf(cookie, body));
        return ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE, RefreshCookies.cleared().toString()).build();
    }

    @AuthenticatedApi
    @GetMapping("/sessions")
    List<SessionResponse> sessions(Authentication authn,
                                   @CookieValue(name = RefreshCookies.NAME, required = false) String cookie) {
        return sessions.list(CurrentUser.id(authn), cookie);
    }

    /** SEC-09, FR-AUTH-02: đăng xuất mọi thiết bị, kể cả thiết bị đang dùng. */
    @AuthenticatedApi
    @PostMapping("/sessions/revoke-all")
    ResponseEntity<Void> revokeAllSessions(Authentication authn) {
        sessions.revokeAll(CurrentUser.id(authn));
        return ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE, RefreshCookies.cleared().toString()).build();
    }

    /** HV-ACC-02: đổi mật khẩu; mọi phiên cũ bị thu hồi, thiết bị đang dùng nhận phiên mới. */
    @AuthenticatedApi
    @PostMapping("/password")
    ResponseEntity<AuthResponse> changePassword(Authentication authn, @Valid @RequestBody ChangePasswordRequest req,
                                                HttpServletRequest http) {
        return RefreshCookies.session(HttpStatus.OK,
                passwords.change(CurrentUser.id(authn), req.currentPassword(), req.newPassword(), deviceLabel(http)), http);
    }

    /** Học viên tự xóa tài khoản (soft delete): mọi phiên bị thu hồi, xóa cookie refresh của thiết bị này. */
    @AuthenticatedApi
    @PostMapping("/account/delete")
    ResponseEntity<Void> deleteAccount(Authentication authn, @Valid @RequestBody DeleteAccountRequest req) {
        deletion.delete(CurrentUser.id(authn), req.password(), req.confirmIdentifier());
        return ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE, RefreshCookies.cleared().toString()).build();
    }

    @AuthenticatedApi
    @DeleteMapping("/sessions/{id}")
    ResponseEntity<Void> revokeSession(Authentication authn, @PathVariable long id) {
        sessions.revoke(CurrentUser.id(authn), id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/verify-email")
    ResponseEntity<Void> verifyEmail(@Valid @RequestBody TokenRequest req) {
        recovery.verifyEmail(req.token());
        return ResponseEntity.noContent().build();
    }

    @AuthenticatedApi
    @PostMapping("/resend-verification")
    ResponseEntity<Void> resend(Authentication authn) {
        recovery.resendVerification(CurrentUser.id(authn));
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/forgot-password")
    ResponseEntity<Void> forgot(@Valid @RequestBody ForgotPasswordRequest req, HttpServletRequest http) {
        recovery.forgotPassword(req.identifier(), ClientIp.of(http));
        return ResponseEntity.accepted().build();
    }

    @PostMapping("/reset-password")
    ResponseEntity<Void> reset(@Valid @RequestBody ResetPasswordRequest req) {
        recovery.resetPassword(req.token(), req.newPassword());
        return ResponseEntity.noContent().build();
    }

    /** FR-AUTH-04: điền sẵn màn thiết lập cho học viên đăng nhập bằng mật khẩu tạm. */
    @AuthenticatedApi
    @GetMapping("/setup")
    SetupInfo setupInfo(Authentication authn) {
        return setup.info(CurrentUser.id(authn));
    }

    /** FR-AUTH-04: thiết lập xong thì mọi phiên cũ bị thu hồi, trả phiên mới. */
    @AuthenticatedApi
    @PostMapping("/setup")
    ResponseEntity<AuthResponse> completeSetup(Authentication authn, @Valid @RequestBody CompleteSetup req, HttpServletRequest http) {
        return RefreshCookies.session(HttpStatus.OK,
                setup.complete(CurrentUser.id(authn), req.newPassword(), req.consent(), deviceLabel(http)), http);
    }

    /** Token trong body thay vì query để không lọt vào log truy cập. */
    @PostMapping("/setup/invite/info")
    InviteInfo inviteInfo(@Valid @RequestBody TokenRequest req) {
        return setup.invite(req.token());
    }

    @PostMapping("/setup/invite")
    ResponseEntity<AuthResponse> completeInvite(@Valid @RequestBody CompleteInvite req, HttpServletRequest http) {
        return RefreshCookies.session(HttpStatus.OK,
                setup.completeByInvite(req.token(), req.newPassword(), req.consent(), deviceLabel(http)), http);
    }

    /** Cookie (web) ưu tiên; không có thì lấy từ body (mobile). */
    private static String tokenOf(String cookie, RefreshRequest body) {
        return cookie != null ? cookie : body == null ? null : body.refreshToken();
    }

    private static String deviceLabel(HttpServletRequest http) {
        String ua = http.getHeader(HttpHeaders.USER_AGENT);
        return ua == null ? null : ua.substring(0, Math.min(ua.length(), 255));
    }
}
