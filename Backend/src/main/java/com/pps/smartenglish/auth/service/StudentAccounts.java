package com.pps.smartenglish.auth.service;

import com.pps.smartenglish.auth.domain.EmailToken.Purpose;
import com.pps.smartenglish.auth.domain.User;
import com.pps.smartenglish.auth.repository.EmailTokenRepository;
import com.pps.smartenglish.auth.repository.UserRepository;
import com.pps.smartenglish.shared.error.ApiException;
import jakarta.persistence.EntityManager;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

/**
 * D-206 (FR-CLS-08): phần tài khoản của việc giáo vụ cấp học viên hàng loạt. Mật khẩu tạm chỉ trả về đúng một lần cho
 * nguồn gọi, DB giữ băm BCrypt. Các hàm ghi phải chạy trong transaction của nguồn gọi.
 */
@Service
public class StudentAccounts {

    public static final Duration TEMP_PASSWORD_TTL = Duration.ofDays(14);
    /** Bỏ ký tự dễ đọc nhầm khi phát giấy: 0/O, 1/l/I. */
    private static final String ALPHABET = "abcdefghijkmnpqrstuvwxyzABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final int TEMP_LENGTH = 10;
    private static final SecureRandom RANDOM = new SecureRandom();

    public enum Kind { STUDENT, STAFF, LOCKED }

    /** Tài khoản có sẵn; username, email đã chuẩn hóa chữ thường, email null nếu tài khoản không có. */
    public record Existing(long id, String username, String email, Kind kind, boolean setupPending) {}

    /** Mật khẩu tạm: bản rõ chỉ để giao cho giáo vụ, hash để lưu. */
    public record TempPassword(String plain, String hash) {}

    private final UserRepository users;
    private final PermissionService permissions;
    private final AccountFactory factory;
    private final EmailTokenRepository tokens;
    private final EmailTokenService emailTokens;
    private final PasswordEncoder encoder;
    private final SessionService sessions;
    private final Clock clock;
    private final EntityManager entityManager;

    StudentAccounts(UserRepository users, PermissionService permissions, AccountFactory factory, EmailTokenRepository tokens,
                    EmailTokenService emailTokens, PasswordEncoder encoder, SessionService sessions, Clock clock,
                    EntityManager entityManager) {
        this.entityManager = entityManager;
        this.sessions = sessions;
        this.users = users;
        this.permissions = permissions;
        this.factory = factory;
        this.tokens = tokens;
        this.emailTokens = emailTokens;
        this.encoder = encoder;
        this.clock = clock;
    }

    /** Theo tên đăng nhập (khóa chính của dòng nhập, D-208). */
    public Map<String, Existing> findByUsernames(Collection<String> usernames) {
        return usernames.isEmpty() ? new HashMap<>() : index(users.findByUsernameIn(usernames), User::getUsername);
    }

    /** Theo email, để báo dòng có email đã thuộc tài khoản khác. */
    public Map<String, Existing> findByEmails(Collection<String> emails) {
        return emails.isEmpty() ? new HashMap<>() : index(users.findByEmailIn(emails), User::getEmail);
    }

    private Map<String, Existing> index(List<User> found, java.util.function.Function<User, String> key) {
        Map<String, Existing> out = new HashMap<>();
        var staff = permissions.staffAmong(found.stream().map(User::getId).toList());
        for (User u : found) {
            Kind kind = staff.contains(u.getId()) ? Kind.STAFF : u.getStatus() == User.Status.LOCKED ? Kind.LOCKED : Kind.STUDENT;
            out.put(key.apply(u), new Existing(u.getId(), u.getUsername(), u.getEmail(), kind, u.isSetupPending()));
        }
        return out;
    }

    /** email null khi học viên không có email (chỉ giao được bằng mật khẩu tạm). */
    public long create(String username, String email, String displayName, LocalDate dateOfBirth) {
        return factory.createProvisioned(username, email, displayName, dateOfBirth).getId();
    }

    /**
     * Sinh và băm sẵn n mật khẩu tạm. BCrypt cost 12 tốn khoảng 0,25 giây mỗi lần nên chạy song song và ngoài transaction
     * để 500 dòng không giữ khóa lớp hàng chục giây.
     */
    public List<TempPassword> newTempPasswords(int n) {
        return IntStream.range(0, n).parallel().mapToObj(i -> {
            String plain = randomPassword();
            return new TempPassword(plain, encoder.encode(plain));
        }).toList();
    }

    /** Khóa mọi tài khoản có sẵn của lô theo id tăng dần trước khi ghi dòng đầu tiên; thứ tự dòng trong file là tùy ý. */
    public void lockAll(Collection<Long> userIds) {
        if (!userIds.isEmpty()) {
            users.lockRows(userIds);
        }
    }

    /**
     * Khóa dòng rồi nạp lại: khi nhập lô, planner đã nạp entity trước đó nên phải refresh. Tài khoản bị khóa, tự xóa hoặc học viên
     * vừa tự đặt mật khẩu (hết chờ thiết lập) sau lúc lập kế hoạch thì hủy cả lô, không đè. Tài khoản có sẵn đã được lockAll khóa từ trước.
     */
    private User locked(long userId) {
        users.lockRow(userId);
        User u = users.findById(userId).orElseThrow();
        entityManager.refresh(u);
        if (u.isDeleted() || u.getStatus() == User.Status.LOCKED || !u.isSetupPending()) {
            throw ApiException.of(HttpStatus.CONFLICT, "provision_conflict");
        }
        return u;
    }

    /** Giao mật khẩu tạm; link mời cũ mất hiệu lực. */
    public void useTempPassword(long userId, TempPassword password) {
        User u = locked(userId);
        Instant now = clock.instant();
        u.issueCredential(password.hash(), now.plus(TEMP_PASSWORD_TTL));
        users.save(u);
        tokens.retireUnused(userId, Purpose.INVITE, now);
    }

    /** Gửi link mời (sau commit); link cũ và mật khẩu tạm cũ mất hiệu lực. Nguồn gọi bảo đảm tài khoản có email. */
    public void sendInvite(long userId) {
        User u = locked(userId);
        if (!u.hasEmail()) {
            throw new IllegalStateException("Account " + userId + " has no email for the invitation");
        }
        tokens.retireUnused(userId, Purpose.INVITE, clock.instant());
        if (u.getTempPasswordExpiresAt() != null) {
            u.issueCredential(null, null);
            users.save(u);
        }
        emailTokens.issueAndSend(userId, u.getEmail(), Purpose.INVITE);
    }

    /** Kết quả cấp lại mật khẩu: bản rõ chỉ trả về đúng một lần. */
    public record Reset(long userId, String username, String tempPassword, Instant expiresAt) {}

    /**
     * D-208: học viên quên mật khẩu (nhất là tài khoản không có email) nhờ giáo vụ cấp mật khẩu tạm 14 ngày. Tài khoản về trạng thái
     * chờ thiết lập nên lần đăng nhập sau phải đặt mật khẩu mới; mọi phiên và link email chưa dùng bị thu hồi. Chạy trong transaction.
     */
    public Reset resetToTempPassword(String username, TempPassword password) {
        users.idByUsername(username).ifPresent(users::lockRow);
        User u = users.findByUsername(username).filter(x -> !x.isDeleted())
                .orElseThrow(() -> ApiException.invalid("username", "student_username_not_found"));
        if (permissions.isStaff(u.getId())) {
            throw ApiException.invalid("username", "staff_password_reset_forbidden");
        }
        if (u.getStatus() == User.Status.LOCKED) {
            throw ApiException.invalid("username", "account_is_locked");
        }
        return applyReset(u, password, true);
    }

    /** temporary: phải tự đặt mật khẩu mới ở lần đăng nhập sau, hết hạn sau 14 ngày; không thì là mật khẩu thường (nhân sự). */
    Reset applyReset(User u, TempPassword password, boolean temporary) {
        Instant now = clock.instant();
        Instant until = temporary ? now.plus(TEMP_PASSWORD_TTL) : null;
        if (temporary) {
            u.resetWithTempPassword(password.hash(), until);
        } else {
            u.setPasswordHash(password.hash());
        }
        users.saveAndFlush(u);
        tokens.retireAllUnused(u.getId(), now);
        sessions.revokeAll(u.getId());
        return new Reset(u.getId(), u.getUsername(), password.plain(), until);
    }

    static String randomPassword() {
        StringBuilder sb = new StringBuilder(TEMP_LENGTH);
        for (int i = 0; i < TEMP_LENGTH; i++) {
            sb.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
        }
        return sb.toString();
    }
}
