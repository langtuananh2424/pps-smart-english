package com.pps.smartenglish.auth.service;

import com.pps.smartenglish.auth.domain.EmailToken.Purpose;
import com.pps.smartenglish.auth.domain.User;
import com.pps.smartenglish.auth.repository.AccessRepository;
import com.pps.smartenglish.auth.repository.EmailTokenRepository;
import com.pps.smartenglish.auth.repository.UserRepository;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.IntStream;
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

    /** Tài khoản có sẵn theo email (đã chuẩn hóa chữ thường). */
    public record Existing(long id, String email, Kind kind, boolean setupPending) {}

    /** Mật khẩu tạm: bản rõ chỉ để giao cho giáo vụ, hash để lưu. */
    public record TempPassword(String plain, String hash) {}

    private final UserRepository users;
    private final AccessRepository access;
    private final AccountFactory factory;
    private final EmailTokenRepository tokens;
    private final EmailTokenService emailTokens;
    private final PasswordEncoder encoder;
    private final Clock clock;

    StudentAccounts(UserRepository users, AccessRepository access, AccountFactory factory, EmailTokenRepository tokens,
                    EmailTokenService emailTokens, PasswordEncoder encoder, Clock clock) {
        this.users = users;
        this.access = access;
        this.factory = factory;
        this.tokens = tokens;
        this.emailTokens = emailTokens;
        this.encoder = encoder;
        this.clock = clock;
    }

    public Map<String, Existing> findByEmails(Collection<String> emails) {
        Map<String, Existing> out = new HashMap<>();
        if (emails.isEmpty()) {
            return out;
        }
        List<User> found = users.findByEmailIn(emails);
        Set<Long> staff = new HashSet<>();
        if (!found.isEmpty()) {
            access.roleCodesOfUsers(found.stream().map(User::getId).toList()).forEach(r -> {
                if (!"STUDENT".equals(r[1])) {
                    staff.add(((Number) r[0]).longValue());
                }
            });
        }
        for (User u : found) {
            Kind kind = staff.contains(u.getId()) ? Kind.STAFF : u.getStatus() == User.Status.LOCKED ? Kind.LOCKED : Kind.STUDENT;
            out.put(u.getEmail(), new Existing(u.getId(), u.getEmail(), kind, u.isSetupPending()));
        }
        return out;
    }

    public long create(String email, String displayName, LocalDate dateOfBirth) {
        return factory.createProvisioned(email, displayName, dateOfBirth).getId();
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

    /** Giao mật khẩu tạm; link mời cũ mất hiệu lực. */
    public void useTempPassword(long userId, TempPassword password) {
        User u = users.findById(userId).orElseThrow();
        Instant now = clock.instant();
        u.issueCredential(password.hash(), now.plus(TEMP_PASSWORD_TTL));
        users.save(u);
        tokens.retireUnused(userId, Purpose.INVITE, now);
    }

    /** Gửi link mời (sau commit); link cũ và mật khẩu tạm cũ mất hiệu lực. */
    public void sendInvite(long userId) {
        User u = users.findById(userId).orElseThrow();
        tokens.retireUnused(userId, Purpose.INVITE, clock.instant());
        if (u.getTempPasswordExpiresAt() != null) {
            u.issueCredential(null, null);
            users.save(u);
        }
        emailTokens.issueAndSend(userId, u.getEmail(), Purpose.INVITE);
    }

    static String randomPassword() {
        StringBuilder sb = new StringBuilder(TEMP_LENGTH);
        for (int i = 0; i < TEMP_LENGTH; i++) {
            sb.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
        }
        return sb.toString();
    }
}
