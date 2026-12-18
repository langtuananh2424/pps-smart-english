package com.pps.smartenglish.auth.service;

import com.pps.smartenglish.auth.domain.User;
import com.pps.smartenglish.auth.repository.AccessRepository;
import com.pps.smartenglish.auth.repository.UserRepository;
import com.pps.smartenglish.shared.event.UserCreated;
import java.time.Clock;
import java.time.Instant;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

/** Một chỗ duy nhất tạo tài khoản mới (học viên đăng ký, giáo vụ cấp, nhân sự khởi tạo từ cấu hình). Gọi trong transaction. */
@Component
class AccountFactory {

    private final UserRepository users;
    private final AccessRepository access;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    /** Tên tự sinh khi người dùng không tự chọn (đăng nhập Google, admin cũ): theo phần trước '@' của email, trùng thì nối số. */
    String generateUsername(String seed) {
        return Usernames.generate(seed, users::existsByUsername);
    }

    AccountFactory(UserRepository users, AccessRepository access, ApplicationEventPublisher events, Clock clock) {
        this.users = users;
        this.access = access;
        this.events = events;
        this.clock = clock;
    }

    /** passwordHash null cho tài khoản chỉ đăng nhập bằng nhà cung cấp ngoài; email null nếu không có; verifiedAt null nếu chưa xác thực. */
    User createStudent(String username, String email, String passwordHash, Instant verifiedAt, String displayName,
                       ConsentPolicy.Consent consent) {
        User user = new User(username, email, passwordHash, verifiedAt);
        user.recordConsent(consent.dateOfBirth(), consent.termsVersion(), clock.instant());
        user = users.saveAndFlush(user);
        access.grantRole(user.getId(), "STUDENT", null);
        events.publishEvent(new UserCreated(user.getId(), displayName));
        return user;
    }

    /** Tài khoản giáo vụ cấp (D-206): chưa có mật khẩu và chấp thuận, chờ học viên thiết lập (FR-AUTH-04). */
    User createProvisioned(String username, String email, String displayName, java.time.LocalDate dateOfBirth) {
        User user = users.saveAndFlush(User.provisioned(username, email, dateOfBirth));
        access.grantRole(user.getId(), "STUDENT", null);
        events.publishEvent(new UserCreated(user.getId(), displayName));
        return user;
    }

    /** Nhân sự (admin đầu tiên từ cấu hình, hoặc do admin tạo; grantedBy null khi không có người gán): không qua chấp thuận điều khoản của học viên. */
    User createStaff(String username, String email, String passwordHash, Instant verifiedAt, String displayName,
                     java.util.List<String> roleCodes, Long grantedBy) {
        User user = users.saveAndFlush(new User(username, email, passwordHash, verifiedAt));
        for (String code : roleCodes) {
            if (access.grantRole(user.getId(), code, grantedBy) == 0) {
                throw new IllegalStateException("Không có role " + code);
            }
        }
        events.publishEvent(new UserCreated(user.getId(), displayName));
        return user;
    }
}
