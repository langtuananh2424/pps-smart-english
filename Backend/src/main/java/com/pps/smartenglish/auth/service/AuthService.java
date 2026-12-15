package com.pps.smartenglish.auth.service;

import com.pps.smartenglish.auth.domain.EmailToken.Purpose;
import com.pps.smartenglish.auth.domain.User;
import com.pps.smartenglish.auth.dto.LoginRequest;
import com.pps.smartenglish.auth.dto.RegisterRequest;
import com.pps.smartenglish.auth.repository.UserRepository;
import com.pps.smartenglish.shared.error.ApiException;
import com.pps.smartenglish.shared.ratelimit.RateLimiter;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/** Đăng ký và đăng nhập bằng tên đăng nhập (hoặc email nếu có) + mật khẩu (FR-AUTH-01, FR-AUTH-02, D-208). */
@Service
public class AuthService {

    private static final int MAX_FAILED_LOGINS = 5;
    /** SEC-02: trần theo tài khoản, không phụ thuộc IP, để kẻ dò đổi IP liên tục cũng không thử được quá mức này. */
    static final int MAX_FAILED_LOGINS_PER_ACCOUNT = 20;
    private static final Duration LOGIN_WINDOW = Duration.ofMinutes(15);
    private static final int LOGIN_PER_IP_PER_MINUTE = 25;
    private static final int REGISTER_PER_IP_PER_HOUR = 15;

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final AccountFactory accounts;
    private final ConsentPolicy consents;
    private final EmailTokenService emailTokens;
    private final SessionService sessions;
    private final RateLimiter limiter;
    private final TransactionTemplate tx;
    private final Clock clock;
    /** So khớp với hash giả khi email không tồn tại để thời gian phản hồi không lộ ra. */
    private final String dummyHash;

    AuthService(UserRepository users, PasswordEncoder encoder, AccountFactory accounts, ConsentPolicy consents,
                EmailTokenService emailTokens, SessionService sessions, RateLimiter limiter,
                TransactionTemplate tx, Clock clock) {
        this.users = users;
        this.encoder = encoder;
        this.accounts = accounts;
        this.consents = consents;
        this.emailTokens = emailTokens;
        this.sessions = sessions;
        this.limiter = limiter;
        this.tx = tx;
        this.clock = clock;
        this.dummyHash = encoder.encode("dummy-password-for-timing");
    }

    public LoginResult register(RegisterRequest req, String ip, String deviceLabel) {
        limiter.requireHit("rl:register:ip:" + ip, REGISTER_PER_IP_PER_HOUR, Duration.ofHours(1), "register:ip:" + ip);
        if (!Usernames.valid(req.username())) {
            throw ApiException.validation("username", Usernames.RULE);
        }
        PasswordRules.check(req.password(), "password");
        ConsentPolicy.Consent consent = consents.require(req.consent());
        String hash = encoder.encode(req.password());
        User user;
        try {
            user = tx.execute(status -> {
                if (users.existsByUsername(req.username())) {
                    throw taken("username", "Tên đăng nhập đã được sử dụng");
                }
                if (req.email() != null && users.existsByEmail(req.email())) {
                    throw taken("email", "Email đã được sử dụng");
                }
                User u = accounts.createStudent(req.username(), req.email(), hash, null, req.displayName(), consent);
                if (u.hasEmail()) {
                    emailTokens.issueAndSend(u.getId(), u.getEmail(), Purpose.VERIFY); // thư gửi sau commit
                }
                return u;
            });
        } catch (DataIntegrityViolationException e) { // hai request cùng tên hoặc email đua nhau
            throw new ApiException(HttpStatus.CONFLICT, "conflict", "Tên đăng nhập hoặc email đã được sử dụng");
        }
        return sessions.open(user, deviceLabel);
    }

    public LoginResult login(LoginRequest req, String ip, String deviceLabel) {
        limiter.requireHit("rl:login:ip:" + ip, LOGIN_PER_IP_PER_MINUTE, Duration.ofMinutes(1), "login:ipcap:" + ip);
        String counter = "rl:login:" + req.identifier() + ":" + ip;
        String fallback = "login:ip:" + ip;
        // Đếm trước BCrypt (mỗi lần thử tính một lần) để request song song không vượt được giới hạn; đăng nhập đúng thì xóa.
        limiter.requireHit(counter, MAX_FAILED_LOGINS, LOGIN_WINDOW, fallback);
        User user = find(req.identifier());
        // Trần theo tài khoản đếm theo id (không theo chuỗi gõ vào) để xen kẽ tên đăng nhập và email không nhân đôi số lần thử.
        String accountKey = user == null ? req.identifier() : accountKey(user);
        String account = accountCounter(accountKey);
        limiter.requireHit(account, MAX_FAILED_LOGINS_PER_ACCOUNT, LOGIN_WINDOW, accountFallback(accountKey));

        // Tài khoản đã xóa coi như không tồn tại, kể cả khi ai đó gõ đúng tên, email giữ chỗ và mật khẩu cũ.
        boolean hasPassword = user != null && user.getPasswordHash() != null && !user.isDeleted();
        // Mật khẩu quá 72 byte chắc chắn sai (đăng ký đã chặn); so với chuỗi rỗng để khỏi ném lỗi của BCrypt.
        String attempt = PasswordRules.tooLong(req.password()) ? "" : req.password();
        boolean matches = encoder.matches(attempt, hasPassword ? user.getPasswordHash() : dummyHash);
        if (!hasPassword || !matches) {
            throw ApiException.unauthenticated();
        }
        limiter.reset(counter, fallback);
        limiter.reset(account, accountFallback(accountKey));
        if (user.getStatus() == User.Status.LOCKED) {
            throw new ApiException(HttpStatus.FORBIDDEN, "account_locked", "Tài khoản đã bị khóa");
        }
        Instant tempUntil = user.isSetupPending() ? user.getTempPasswordExpiresAt() : null;
        if (tempUntil != null && !tempUntil.isAfter(clock.instant())) { // FR-AUTH-04: mật khẩu tạm có hạn
            throw new ApiException(HttpStatus.FORBIDDEN, "temp_password_expired",
                    "Mật khẩu tạm đã hết hạn. Liên hệ giáo vụ để được cấp lại");
        }
        return sessions.open(user, deviceLabel);
    }

    /** Có '@' thì tra theo email, không thì theo tên đăng nhập (D-208). */
    private User find(String identifier) {
        return (Usernames.looksLikeEmail(identifier) ? users.findByEmail(identifier) : users.findByUsername(identifier)).orElse(null);
    }

    static String accountKey(User user) {
        return "id:" + user.getId();
    }

    static String accountCounter(String key) {
        return "rl:login:acct:" + key;
    }

    static String accountFallback(String key) {
        return "login:acct:" + key;
    }

    /** 409 kèm ô bị trùng để form báo đúng chỗ. */
    private static ApiException taken(String field, String message) {
        return new ApiException(HttpStatus.CONFLICT, "conflict", message, java.util.Map.of(field, message), null);
    }
}
