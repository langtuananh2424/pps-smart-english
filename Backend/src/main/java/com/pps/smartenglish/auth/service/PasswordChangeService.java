package com.pps.smartenglish.auth.service;

import com.pps.smartenglish.auth.domain.User;
import com.pps.smartenglish.auth.repository.UserRepository;
import com.pps.smartenglish.shared.error.ApiException;
import com.pps.smartenglish.shared.ratelimit.RateLimiter;
import java.time.Duration;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * HV-ACC-02, FR-AUTH-02: đổi mật khẩu khi đã đăng nhập. Đổi xong thu hồi mọi phiên (thiết bị lạ mất
 * quyền ngay) rồi mở phiên mới cho thiết bị đang dùng để người đổi không bị đăng xuất.
 */
@Service
public class PasswordChangeService {

    /** Chặn dò mật khẩu hiện tại qua một access token bị lộ. */
    private static final int MAX_ATTEMPTS = 5;
    private static final Duration WINDOW = Duration.ofMinutes(15);

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final SessionService sessions;
    private final RateLimiter limiter;
    private final TransactionTemplate tx;

    PasswordChangeService(UserRepository users, PasswordEncoder encoder, SessionService sessions, RateLimiter limiter,
                          TransactionTemplate tx) {
        this.users = users;
        this.encoder = encoder;
        this.sessions = sessions;
        this.limiter = limiter;
        this.tx = tx;
    }

    public LoginResult change(long userId, String currentPassword, String newPassword, String deviceLabel) {
        PasswordRules.check(newPassword, "newPassword");
        String key = "rl:pwchange:" + userId;
        String fallback = "pwchange:" + userId;
        limiter.requireHit(key, MAX_ATTEMPTS, WINDOW, fallback);
        String hash = encoder.encode(newPassword); // băm trước, không giữ khóa dòng user
        LoginResult result = tx.execute(status -> {
            users.lockRow(userId);
            User u = users.findById(userId).filter(x -> !x.isDeleted()).orElseThrow(ApiException::unauthenticated);
            if (u.getStatus() == User.Status.LOCKED) {
                throw ApiException.of(HttpStatus.FORBIDDEN, "account_locked");
            }
            if (u.getPasswordHash() == null) {
                throw ApiException.of(HttpStatus.CONFLICT, "no_password");
            }
            String attempt = PasswordRules.tooLong(currentPassword) ? "" : currentPassword;
            if (!encoder.matches(attempt, u.getPasswordHash())) {
                throw ApiException.invalid("currentPassword", "current_password_incorrect");
            }
            if (encoder.matches(newPassword, u.getPasswordHash())) {
                throw ApiException.invalid("newPassword", "new_password_same");
            }
            u.setPasswordHash(hash);
            sessions.revokeAll(userId); // flush mật khẩu mới trước khi chạy UPDATE thu hồi
            return sessions.open(u, deviceLabel); // còn giữ khóa: khóa tài khoản đến sau sẽ thu hồi cả phiên này
        });
        limiter.reset(key, fallback);
        return result;
    }
}
