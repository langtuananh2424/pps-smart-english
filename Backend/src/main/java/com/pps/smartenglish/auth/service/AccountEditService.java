package com.pps.smartenglish.auth.service;

import com.pps.smartenglish.auth.domain.EmailToken.Purpose;
import com.pps.smartenglish.auth.domain.User;
import com.pps.smartenglish.auth.dto.AccountAdminDtos.AccountView;
import com.pps.smartenglish.auth.dto.AccountAdminDtos.ResetPasswordResult;
import com.pps.smartenglish.auth.dto.AccountAdminDtos.UpdateAccountRequest;
import com.pps.smartenglish.auth.repository.EmailTokenRepository;
import com.pps.smartenglish.auth.repository.UserRepository;
import com.pps.smartenglish.auth.service.StudentAccounts.Reset;
import com.pps.smartenglish.auth.service.StudentAccounts.TempPassword;
import com.pps.smartenglish.profile.dto.UpdateMeRequest;
import com.pps.smartenglish.profile.service.ProfileService;
import com.pps.smartenglish.shared.audit.AuditRecorder;
import com.pps.smartenglish.shared.error.ApiException;
import com.pps.smartenglish.shared.ratelimit.RateLimiter;
import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * FR-ADM-07: admin sửa họ tên, tên đăng nhập, email và đặt lại mật khẩu của người khác. Mật khẩu do máy sinh, trả về đúng một lần
 * để admin giao cho chủ tài khoản; nhật ký không chứa mật khẩu.
 */
@Service
public class AccountEditService {

    private static final String RBAC = "rbac.manage";

    private final AccountAdminService accounts;
    private final StudentAccounts students;
    private final UserRepository users;
    private final EmailTokenRepository tokens;
    private final EmailTokenService emailTokens;
    private final ProfileService profiles;
    private final PermissionService permissions;
    private final SessionService sessions;
    private final RateLimiter limiter;
    private final AuditRecorder audit;
    private final TransactionTemplate tx;
    private final Clock clock;

    AccountEditService(AccountAdminService accounts, StudentAccounts students, UserRepository users, EmailTokenRepository tokens,
                       EmailTokenService emailTokens, ProfileService profiles, PermissionService permissions, SessionService sessions,
                       RateLimiter limiter, AuditRecorder audit, TransactionTemplate tx, Clock clock) {
        this.accounts = accounts;
        this.students = students;
        this.users = users;
        this.tokens = tokens;
        this.emailTokens = emailTokens;
        this.profiles = profiles;
        this.permissions = permissions;
        this.sessions = sessions;
        this.limiter = limiter;
        this.audit = audit;
        this.tx = tx;
        this.clock = clock;
    }

    /** Chỉ ghi trường thật sự đổi; không đổi gì thì trả trạng thái hiện tại, không ghi nhật ký. */
    public AccountView update(long id, UpdateAccountRequest req) {
        try {
            return tx.execute(s -> apply(id, req));
        } catch (DataIntegrityViolationException e) { // hai request cùng tên hoặc email đua nhau
            throw ApiException.of(HttpStatus.CONFLICT, "conflict");
        }
    }

    private AccountView apply(long id, UpdateAccountRequest req) {
        User u = editable(id);
        Map<String, Object> before = new LinkedHashMap<>();
        Map<String, Object> after = new LinkedHashMap<>();
        String name = profiles.displayName(id);
        if (req.displayName() != null && !req.displayName().strip().equals(name)) {
            profiles.update(id, new UpdateMeRequest(req.displayName().strip(), null));
            before.put("displayName", name);
            after.put("displayName", req.displayName().strip());
        }
        if (req.username() != null && !req.username().equals(u.getUsername())) {
            if (users.existsByUsername(req.username())) {
                throw AuthService.taken("username", "username_taken");
            }
            before.put("username", u.getUsername());
            after.put("username", req.username());
            u.rename(req.username());
        }
        String email = req.email() == null ? u.getEmail() : req.email().isEmpty() ? null : req.email();
        boolean emailChanged = !Objects.equals(email, u.getEmail());
        if (emailChanged) {
            if (email != null && users.existsByEmail(email)) {
                throw AuthService.taken("email", "email_taken");
            }
            before.put("email", u.getEmail());
            after.put("email", email);
            u.changeEmail(email);
        }
        if (after.isEmpty()) {
            return accounts.view(u);
        }
        users.saveAndFlush(u);
        audit.record("UPDATE", "USER", id, before, after, req.reason().strip());
        if (emailChanged) {
            afterEmailChange(u);
        }
        return accounts.view(u);
    }

    /** Link đã gửi tới hộp thư cũ phải mất hiệu lực, nếu không chủ hộp thư cũ vẫn đặt lại được mật khẩu. */
    private void afterEmailChange(User u) {
        tokens.retireAllUnused(u.getId(), clock.instant());
        if (u.hasEmail()) {
            // Học viên được mời qua email mà chưa thiết lập: gửi lại link mời tới email mới.
            boolean invited = u.isSetupPending() && u.getTempPasswordExpiresAt() == null;
            emailTokens.issueAndSend(u.getId(), u.getEmail(), invited ? Purpose.INVITE : Purpose.VERIFY);
        }
        sessions.revokeAll(u.getId());
    }

    /** Học viên nhận mật khẩu tạm 14 ngày và phải tự đặt mật khẩu mới (như FR-CLS-08); nhân sự nhận mật khẩu dùng được ngay. */
    public ResetPasswordResult resetPassword(long id, String reason) {
        TempPassword pw = students.newTempPasswords(1).get(0); // BCrypt chậm: băm ngoài transaction
        Reset done = tx.execute(s -> {
            User u = editable(id);
            if (u.getStatus() == User.Status.LOCKED) {
                throw ApiException.of(HttpStatus.CONFLICT, "account_locked").message("account_locked_unlock_first");
            }
            Reset r = students.applyReset(u, pw, u.isSetupPending() || !isStaff(id));
            Map<String, Object> after = new LinkedHashMap<>();
            after.put("username", r.username());
            after.put("expiresAt", r.expiresAt() == null ? null : r.expiresAt().toString());
            audit.record("RESET_PASSWORD", "USER", id, null, after, reason.strip());
            return r;
        });
        // Người vừa quên mật khẩu thường đã thử sai nhiều lần: không bắt chờ hết trần đăng nhập.
        String key = "id:" + id;
        limiter.reset(AuthService.accountCounter(key), AuthService.accountFallback(key));
        return new ResetPasswordResult(done.username(), done.tempPassword(), done.expiresAt());
    }

    /** Email đủ cho form sửa, nên đòi đúng quyền như khi sửa. */
    public AccountView detail(long id) {
        AccountView view = accounts.detail(id);
        requireRbacForStaff(id);
        return view;
    }

    private User editable(long id) {
        long actor = AccountAdminService.actor();
        if (id == actor) {
            throw ApiException.of(HttpStatus.CONFLICT, "self_edit");
        }
        User u = accounts.requireNotDeleted(id);
        requireRbacForStaff(id);
        return u;
    }

    /** Đổi email hay mật khẩu của nhân sự là chiếm được quyền của họ, nên người chỉ được cấp riêng user.lock không làm được. */
    private void requireRbacForStaff(long id) {
        if (isStaff(id) && !permissions.has(AccountAdminService.actor(), RBAC)) {
            throw ApiException.of(HttpStatus.FORBIDDEN, "staff_account").message("staff_account_edit_forbidden");
        }
    }

    /** Có vai trò nhân sự, hoặc là học viên được cấp riêng thêm quyền ngoài quyền học. */
    private boolean isStaff(long id) {
        return permissions.roleCodes(id).stream().anyMatch(r -> !"STUDENT".equals(r))
                || permissions.effective(id).stream().anyMatch(p -> !"learn.access".equals(p));
    }
}
