package com.pps.smartenglish.auth.service;

import com.pps.smartenglish.auth.domain.User;
import com.pps.smartenglish.auth.repository.AccessRepository;
import com.pps.smartenglish.auth.repository.UserRepository;
import java.time.Clock;
import java.util.Locale;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Admin đầu tiên lấy từ cấu hình (ADMIN_USERNAME, ADMIN_PASSWORD, ADMIN_EMAIL không bắt buộc; D-208) để staging/production có
 * người quản trị mà không chạy SQL tay.
 * Chưa có tên đăng nhập thì tạo tài khoản ADMIN; có ADMIN_EMAIL thì email coi như đã xác thực (người vận hành tự khai, staging không
 * có SMTP). Đã có tài khoản thì chỉ gán thêm ADMIN, không bao giờ đổi mật khẩu: admin đổi mật khẩu trong ứng dụng thì khởi động lại
 * không ghi đè. Tài khoản có sẵn chỉ được gán khi ADMIN_PASSWORD khớp mật khẩu của nó: ai cũng đăng ký được tên đăng nhập trước khi
 * cấu hình có mặt, biết mật khẩu mới chứng minh được tài khoản là của người vận hành.
 */
@Service
public class AdminBootstrapService {

    public enum Outcome { CREATED, GRANTED, ALREADY_ADMIN, SKIPPED_UNPROVEN }

    static final String ROLE = "ADMIN";
    static final int MIN_PASSWORD_LENGTH = 12;
    private static final int MAX_DISPLAY_NAME = 100;
    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    private static final Logger log = LoggerFactory.getLogger(AdminBootstrapService.class);

    private final UserRepository users;
    private final AccessRepository access;
    private final AccountFactory accounts;
    private final PasswordEncoder encoder;
    private final TransactionTemplate tx;
    private final Clock clock;

    AdminBootstrapService(UserRepository users, AccessRepository access, AccountFactory accounts, PasswordEncoder encoder,
                          TransactionTemplate tx, Clock clock) {
        this.users = users;
        this.access = access;
        this.accounts = accounts;
        this.encoder = encoder;
        this.tx = tx;
        this.clock = clock;
    }

    /**
     * password null hoặc rỗng: chỉ xác nhận tài khoản đã là admin (người vận hành đã xóa mật khẩu khỏi .env sau lần đầu).
     * email null hoặc rỗng: admin không có email. Cấu hình sai thì ném IllegalStateException để backend không khởi động;
     * thông báo không bao giờ chứa mật khẩu.
     */
    public Outcome ensure(String rawUsername, String rawEmail, String password, String displayName) {
        String username = normalizeUsername(rawUsername);
        String email = normalizeEmail(rawEmail);
        String name = displayName == null || displayName.isBlank() ? "Quản trị viên" : displayName.strip();
        if (name.length() > MAX_DISPLAY_NAME) {
            throw new IllegalStateException("ADMIN_DISPLAY_NAME must be at most " + MAX_DISPLAY_NAME + " characters");
        }
        String pass = password == null || password.isEmpty() ? null : password;
        if (pass != null) {
            checkPassword(pass);
        }
        try {
            return tx.execute(s -> apply(username, email, pass, name));
        } catch (DataIntegrityViolationException e) {
            // hai backend cùng khởi động và cùng chèn: lần sau thấy tài khoản của bên kia
            return tx.execute(s -> apply(username, email, pass, name));
        }
    }

    private Outcome apply(String username, String email, String password, String name) {
        User existing = users.findByUsername(username).orElse(null);
        if (existing == null) {
            if (password == null) {
                throw new IllegalStateException("Account " + username + " does not exist: ADMIN_PASSWORD is required to create the admin");
            }
            if (email != null && users.existsByEmail(email)) {
                throw new IllegalStateException("ADMIN_EMAIL belongs to another account: leave it empty or use another email");
            }
            accounts.createStaff(username, email, encoder.encode(password), email == null ? null : clock.instant(), name, java.util.List.of(ROLE), null);
            log.info("Created admin account {} from configuration", username);
            return Outcome.CREATED;
        }
        if (access.roleCodesOf(existing.getId()).contains(ROLE)) {
            return Outcome.ALREADY_ADMIN;
        }
        if (existing.isDeleted() || password == null || existing.getPasswordHash() == null
                || !encoder.matches(password, existing.getPasswordHash())) {
            log.warn("ADMIN not granted to {}: the account exists but ADMIN_PASSWORD does not match its password, so it may not belong "
                    + "to the operator. Set that account's password or use another ADMIN_USERNAME", username);
            return Outcome.SKIPPED_UNPROVEN;
        }
        access.grantRole(existing.getId(), ROLE, null);
        log.info("Granted ADMIN to existing account {} from configuration; password unchanged", username);
        if (existing.getStatus() == User.Status.LOCKED) {
            log.warn("Admin account {} is locked and cannot sign in", username);
        }
        return Outcome.GRANTED;
    }

    private static String normalizeUsername(String raw) {
        String username = Usernames.normalize(raw == null ? "" : raw);
        if (!Usernames.valid(username)) {
            throw new IllegalStateException("ADMIN_USERNAME is invalid: " + Usernames.MIN + "-" + Usernames.MAX + " characters of a-z, 0-9, dot or underscore, starting with a letter or digit");
        }
        return username;
    }

    private static String normalizeEmail(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String email = raw.strip().toLowerCase(Locale.ROOT);
        if (email.length() > 255 || !EMAIL.matcher(email).matches()) {
            throw new IllegalStateException("ADMIN_EMAIL is not a valid email");
        }
        return email;
    }

    private static void checkPassword(String password) {
        if (password.length() < MIN_PASSWORD_LENGTH) {
            throw new IllegalStateException("ADMIN_PASSWORD must be at least " + MIN_PASSWORD_LENGTH + " characters");
        }
        if (PasswordRules.tooLong(password)) {
            throw new IllegalStateException("ADMIN_PASSWORD must be at most " + PasswordRules.BCRYPT_MAX_BYTES + " bytes");
        }
        if (password.contains("change-me")) { // giá trị mẫu của .env.example
            throw new IllegalStateException("ADMIN_PASSWORD is still the sample value, set your own password");
        }
    }
}
