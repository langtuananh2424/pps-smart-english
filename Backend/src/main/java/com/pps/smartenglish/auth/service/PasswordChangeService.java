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
        User user = tx.execute(status -> {
            User u = users.findById(userId).orElseThrow(ApiException::unauthenticated);
            if (u.getPasswordHash() == null) {
                throw new ApiException(HttpStatus.CONFLICT, "no_password",
                        "Tài khoản này đăng nhập bằng Google nên chưa có mật khẩu. Dùng Quên mật khẩu để tạo mật khẩu");
            }
            String attempt = PasswordRules.tooLong(currentPassword) ? "" : currentPassword;
            if (!encoder.matches(attempt, u.getPasswordHash())) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "validation_failed", "Dữ liệu không hợp lệ",
                        Map.of("currentPassword", "Mật khẩu hiện tại không đúng"), null);
            }
            if (encoder.matches(newPassword, u.getPasswordHash())) {
                throw ApiException.validation("newPassword", "Mật khẩu mới phải khác mật khẩu hiện tại");
            }
            u.setPasswordHash(encoder.encode(newPassword));
            sessions.revokeAll(userId); // flush mật khẩu mới trước khi chạy UPDATE thu hồi
            return u;
        });
        limiter.reset(key, fallback);
        return sessions.open(user, deviceLabel);
    }
}
