package com.pps.smartenglish.auth.service;

import com.pps.smartenglish.auth.domain.User;
import com.pps.smartenglish.auth.repository.AccessRepository;
import com.pps.smartenglish.auth.repository.EmailTokenRepository;
import com.pps.smartenglish.auth.repository.UserIdentityRepository;
import com.pps.smartenglish.auth.repository.UserRepository;
import com.pps.smartenglish.shared.audit.AuditRecorder;
import com.pps.smartenglish.shared.error.ApiException;
import com.pps.smartenglish.shared.event.AccountDeleted;
import com.pps.smartenglish.shared.event.AccountDeleting;
import com.pps.smartenglish.shared.ratelimit.RateLimiter;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Học viên tự xóa tài khoản (soft delete, quyết định của chủ dự án 2026-12-15). Có hiệu lực ngay, không có thời gian chờ:
 * giữ nguyên dòng users và mọi dữ liệu học, đơn hàng, nhật ký; đổi trạng thái sang DELETED, nhả email gốc để đăng ký lại được,
 * gỡ liên kết Google, thu hồi mọi phiên và link email, rồi phát {@link AccountDeleted} cho module khác dọn phần của mình.
 * Tài khoản nhân sự không tự xóa được (quản trị viên quản lý), nên không bao giờ làm mất quản trị viên cuối cùng.
 */
@Service
public class AccountDeletionService {

    /** Chặn dò mật khẩu qua một access token bị lộ, giống đổi mật khẩu. */
    private static final int MAX_ATTEMPTS = 5;
    private static final Duration WINDOW = Duration.ofMinutes(15);
    private static final String STUDENT = "STUDENT";

    private final UserRepository users;
    private final AccessRepository access;
    private final UserIdentityRepository identities;
    private final EmailTokenRepository emailTokens;
    private final SessionService sessions;
    private final PasswordEncoder encoder;
    private final RateLimiter limiter;
    private final AuditRecorder audit;
    private final ApplicationEventPublisher events;
    private final TransactionTemplate tx;
    private final Clock clock;

    AccountDeletionService(UserRepository users, AccessRepository access, UserIdentityRepository identities,
                           EmailTokenRepository emailTokens, SessionService sessions, PasswordEncoder encoder,
                           RateLimiter limiter, AuditRecorder audit, ApplicationEventPublisher events,
                           TransactionTemplate tx, Clock clock) {
        this.users = users;
        this.access = access;
        this.identities = identities;
        this.emailTokens = emailTokens;
        this.sessions = sessions;
        this.encoder = encoder;
        this.limiter = limiter;
        this.audit = audit;
        this.events = events;
        this.tx = tx;
        this.clock = clock;
    }

    public void delete(long userId, String password, String confirm) {
        String key = "rl:delete-account:" + userId;
        String fallback = "delete-account:" + userId;
        limiter.requireHit(key, MAX_ATTEMPTS, WINDOW, fallback);
        tx.executeWithoutResult(status -> {
            events.publishEvent(new AccountDeleting(userId)); // khóa lớp trước user, cùng thứ tự với nhập lô và xếp lớp
            users.lockRow(userId);
            User user = users.findById(userId).filter(u -> !u.isDeleted()).orElseThrow(ApiException::unauthenticated);
            requireStudentOnly(userId);
            requireConfirmed(user, password, confirm);
            Instant now = clock.instant();
            user.markDeleted(now);
            users.saveAndFlush(user);
            identities.retireAll(userId);
            emailTokens.retireAllUnused(userId, now);
            sessions.revokeAll(userId);
            events.publishEvent(new AccountDeleted(userId));
            audit.record("SELF_DELETE", "USER", userId, Map.of("status", "ACTIVE"), Map.of("status", "DELETED"),
                    "Học viên tự xóa tài khoản");
        });
        limiter.reset(key, fallback);
    }

    private void requireStudentOnly(long userId) {
        var roles = access.roleCodesOf(userId);
        if (roles.stream().anyMatch(r -> !STUDENT.equals(r))) {
            throw ApiException.of(HttpStatus.CONFLICT, "staff_account").message("staff_account_no_self_delete");
        }
    }

    /** Gõ lại tên đăng nhập, hoặc email nếu tài khoản có email (không phân biệt hoa thường, D-208). */
    private void requireConfirmed(User user, String password, String confirm) {
        String typed = confirm == null ? "" : confirm.strip().toLowerCase(Locale.ROOT);
        boolean matches = typed.equals(user.getUsername()) || (user.hasEmail() && typed.equals(user.getEmail().toLowerCase(Locale.ROOT)));
        if (!matches) {
            throw ApiException.invalid("confirmIdentifier", "confirm_identifier_mismatch");
        }
        if (user.getPasswordHash() == null) {
            return; // chỉ đăng nhập Google: gõ đúng tên đăng nhập hoặc email là đủ
        }
        if (password == null || password.isEmpty()) {
            throw ApiException.invalid("password", "password_confirm_required");
        }
        String attempt = PasswordRules.tooLong(password) ? "" : password;
        if (!encoder.matches(attempt, user.getPasswordHash())) {
            throw ApiException.invalid("password", "password_incorrect");
        }
    }
}
