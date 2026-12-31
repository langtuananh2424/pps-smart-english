package com.pps.smartenglish.auth.service;

import com.pps.smartenglish.auth.domain.EmailToken.Purpose;
import com.pps.smartenglish.auth.domain.User;
import com.pps.smartenglish.auth.repository.UserRepository;
import com.pps.smartenglish.shared.error.ApiException;
import com.pps.smartenglish.shared.ratelimit.RateLimiter;
import java.time.Clock;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Xác thực email, gửi lại thư xác thực, quên và đặt lại mật khẩu. */
@Service
public class AccountRecoveryService {

    private static final Duration HOUR = Duration.ofHours(1);
    private static final int MAX_PER_HOUR = 3;

    private final UserRepository users;
    private final EmailTokenService emailTokens;
    private final SessionService sessions;
    private final RateLimiter limiter;
    private final PasswordEncoder encoder;
    private final Clock clock;
    private final int forgotPerIpPerHour;

    AccountRecoveryService(UserRepository users, EmailTokenService emailTokens, SessionService sessions,
                           RateLimiter limiter, PasswordEncoder encoder, Clock clock,
                           @Value("${app.forgot-password.ip-limit}") int forgotPerIpPerHour) {
        this.forgotPerIpPerHour = forgotPerIpPerHour;
        this.users = users;
        this.emailTokens = emailTokens;
        this.sessions = sessions;
        this.limiter = limiter;
        this.encoder = encoder;
        this.clock = clock;
    }

    @Transactional
    public void verifyEmail(String token) {
        long userId = emailTokens.consume(token, Purpose.VERIFY);
        users.markVerified(userId, clock.instant());
    }

    public void resendVerification(long userId) {
        User user = users.findById(userId).orElseThrow(ApiException::unauthenticated);
        if (!user.hasEmail()) {
            throw ApiException.of(HttpStatus.CONFLICT, "no_email");
        }
        if (user.getEmailVerifiedAt() != null) {
            return;
        }
        limiter.requireHit("rl:resend:" + userId, MAX_PER_HOUR, HOUR, "resend:" + userId);
        emailTokens.issueAndSend(userId, user.getEmail(), Purpose.VERIFY);
    }

    /**
     * identifier là tên đăng nhập hoặc email. Luôn trả bình thường: không để phản hồi lộ tài khoản có tồn tại, có email hay đã
     * bị giới hạn. Tài khoản không có email không nhận được thư: lấy lại mật khẩu qua giáo vụ (cấp mật khẩu tạm, D-208).
     */
    public void forgotPassword(String identifier, String ip) {
        // Tài khoản trước, mạng sau: người bấm quá lượt của mình không ăn vào lượt chung của cả trường (D-271).
        if (!limiter.hit("rl:forgot:email:" + identifier, MAX_PER_HOUR, HOUR, "forgot:email:" + identifier)
                || !limiter.hit("rl:forgot:ip:" + ip, forgotPerIpPerHour, HOUR, "forgot:ip:" + ip)) {
            return;
        }
        (Usernames.looksLikeEmail(identifier) ? users.findByEmail(identifier) : users.findByUsername(identifier))
                .filter(u -> !u.isDeleted() && u.hasEmail())
                .ifPresent(u -> emailTokens.issueAndSend(u.getId(), u.getEmail(), Purpose.RESET));
    }

    @Transactional
    public void resetPassword(String token, String newPassword) {
        PasswordRules.check(newPassword, "newPassword");
        emailTokens.requireUsable(token, Purpose.RESET);
        String hash = encoder.encode(newPassword); // băm trước, không giữ khóa dòng user
        long userId = emailTokens.consume(token, Purpose.RESET); // khóa dòng user rồi mới kiểm lại token
        User user = users.findById(userId).filter(u -> !u.isDeleted())
                .orElseThrow(() -> ApiException.of(HttpStatus.BAD_REQUEST, "invalid_token"));
        user.setPasswordHash(hash);
        if (user.getEmailVerifiedAt() == null) { // người dùng đã nhận được thư nên email là của họ
            user.setEmailVerifiedAt(clock.instant());
        }
        sessions.revokeAll(userId); // flush thay đổi ở trên trước khi chạy UPDATE
        // Người có quyền với hộp thư không phải chờ hết trần đăng nhập theo tài khoản (SEC-02) do kẻ khác dò gây ra.
        String key = AuthService.accountKey(user);
        limiter.reset(AuthService.accountCounter(key), AuthService.accountFallback(key));
    }
}
