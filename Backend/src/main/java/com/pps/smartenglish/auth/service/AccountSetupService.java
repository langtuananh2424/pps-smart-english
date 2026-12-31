package com.pps.smartenglish.auth.service;

import com.pps.smartenglish.auth.domain.EmailToken;
import com.pps.smartenglish.auth.domain.EmailToken.Purpose;
import com.pps.smartenglish.auth.domain.User;
import com.pps.smartenglish.auth.dto.ConsentInput;
import com.pps.smartenglish.auth.dto.SetupDtos.InviteInfo;
import com.pps.smartenglish.auth.dto.SetupDtos.SetupInfo;
import com.pps.smartenglish.auth.repository.EmailTokenRepository;
import com.pps.smartenglish.auth.repository.UserRepository;
import com.pps.smartenglish.profile.service.ProfileService;
import com.pps.smartenglish.shared.error.ApiException;
import java.time.Clock;
import java.time.Instant;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * FR-AUTH-04, D-206: thiết lập lần đầu của tài khoản giáo vụ cấp. Một bước gồm mật khẩu mới, ngày sinh và chấp thuận theo
 * FR-AUTH-01; xong thì thu hồi mọi phiên cũ (kể cả phiên đăng nhập bằng mật khẩu tạm) và mở phiên mới.
 */
@Service
public class AccountSetupService {

    private final UserRepository users;
    private final EmailTokenRepository tokens;
    private final EmailTokenService emailTokens;
    private final ConsentPolicy consents;
    private final PasswordEncoder encoder;
    private final SessionService sessions;
    private final ProfileService profiles;
    private final TransactionTemplate tx;
    private final Clock clock;

    AccountSetupService(UserRepository users, EmailTokenRepository tokens, EmailTokenService emailTokens, ConsentPolicy consents,
                        PasswordEncoder encoder, SessionService sessions, ProfileService profiles, TransactionTemplate tx, Clock clock) {
        this.users = users;
        this.tokens = tokens;
        this.emailTokens = emailTokens;
        this.consents = consents;
        this.encoder = encoder;
        this.sessions = sessions;
        this.profiles = profiles;
        this.tx = tx;
        this.clock = clock;
    }

    /** Chặn khu Học viên khi true (LearnerApiInterceptor). */
    public boolean pending(long userId) {
        return users.setupPending(userId).orElse(false);
    }

    public SetupInfo info(long userId) {
        User u = users.findById(userId).orElseThrow(ApiException::unauthenticated);
        return new SetupInfo(u.getUsername(), u.getEmail(), profiles.displayName(userId), u.getDateOfBirth(), u.isSetupPending());
    }

    /** Học viên đã đăng nhập bằng mật khẩu tạm. */
    public LoginResult complete(long userId, String newPassword, ConsentInput consentInput, String deviceLabel) {
        ConsentPolicy.Consent consent = consents.require(consentInput);
        PasswordRules.check(newPassword, "newPassword");
        String hash = encoder.encode(newPassword); // băm trước, không giữ khóa dòng user
        return tx.execute(status -> {
            users.lockRow(userId);
            User u = users.findById(userId).filter(x -> !x.isDeleted()).orElseThrow(ApiException::unauthenticated);
            requireNotLocked(u);
            requirePending(u);
            // Mật khẩu tạm đã qua tay người khác nên mật khẩu mới phải khác.
            if (u.getTempPasswordExpiresAt() != null && u.getPasswordHash() != null && encoder.matches(newPassword, u.getPasswordHash())) {
                throw ApiException.invalid("newPassword", "new_password_same_as_temp");
            }
            finish(u, hash, consent);
            return sessions.open(u, deviceLabel); // còn giữ khóa: khóa tài khoản đến sau sẽ thu hồi cả phiên này
        });
    }

    /** Thông tin điền sẵn cho màn thiết lập mở từ link mời; không dùng token. */
    public InviteInfo invite(String raw) {
        EmailToken t = tokens.findByTokenHash(TokenUtil.hash(raw))
                .filter(x -> x.isUsable(Purpose.INVITE, clock.instant()))
                .orElseThrow(AccountSetupService::invalidInvite);
        User u = users.findById(t.getUserId()).filter(User::isSetupPending).orElseThrow(AccountSetupService::invalidInvite);
        return new InviteInfo(u.getUsername(), u.getEmail(), profiles.displayName(u.getId()), u.getDateOfBirth());
    }

    /** Link mời: dùng token một lần, đặt mật khẩu, đánh dấu email đã xác thực (chủ hộp thư đã nhận link) và đăng nhập luôn. */
    public LoginResult completeByInvite(String raw, String newPassword, ConsentInput consentInput, String deviceLabel) {
        ConsentPolicy.Consent consent = consents.require(consentInput);
        PasswordRules.check(newPassword, "newPassword");
        emailTokens.requireUsable(raw, Purpose.INVITE);
        String hash = encoder.encode(newPassword);
        return tx.execute(status -> {
            long userId;
            try {
                userId = emailTokens.consume(raw, Purpose.INVITE);
            } catch (ApiException e) {
                throw invalidInvite();
            }
            User u = users.findById(userId).filter(x -> !x.isDeleted()).orElseThrow(AccountSetupService::invalidInvite);
            requirePending(u);
            requireNotLocked(u);
            if (u.getEmailVerifiedAt() == null) {
                u.setEmailVerifiedAt(clock.instant());
            }
            finish(u, hash, consent);
            return sessions.open(u, deviceLabel);
        });
    }

    private static void requireNotLocked(User u) {
        if (u.getStatus() == User.Status.LOCKED) {
            throw ApiException.of(HttpStatus.FORBIDDEN, "account_locked");
        }
    }

    private void finish(User u, String passwordHash, ConsentPolicy.Consent consent) {
        Instant now = clock.instant();
        u.recordConsent(consent.dateOfBirth(), consent.termsVersion(), now);
        u.completeSetup(passwordHash);
        users.saveAndFlush(u);
        tokens.retireUnused(u.getId(), Purpose.INVITE, now);
        sessions.revokeAll(u.getId());
    }

    private static void requirePending(User u) {
        if (!u.isSetupPending()) {
            throw ApiException.of(HttpStatus.CONFLICT, "setup_not_pending");
        }
    }

    private static ApiException invalidInvite() {
        return ApiException.of(HttpStatus.BAD_REQUEST, "invalid_token");
    }
}
