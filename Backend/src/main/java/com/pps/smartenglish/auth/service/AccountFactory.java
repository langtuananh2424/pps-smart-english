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

    AccountFactory(UserRepository users, AccessRepository access, ApplicationEventPublisher events, Clock clock) {
        this.users = users;
        this.access = access;
        this.events = events;
        this.clock = clock;
    }

    /** passwordHash null cho tài khoản chỉ đăng nhập bằng nhà cung cấp ngoài; verifiedAt null nếu chưa xác thực. */
    User createStudent(String email, String passwordHash, Instant verifiedAt, String displayName, ConsentPolicy.Consent consent) {
        User user = new User(email, passwordHash, verifiedAt);
        user.recordConsent(consent.dateOfBirth(), consent.termsVersion(), clock.instant());
        user = users.saveAndFlush(user);
        access.grantRole(user.getId(), "STUDENT", null);
        events.publishEvent(new UserCreated(user.getId(), displayName));
        return user;
    }

    /** Tài khoản giáo vụ cấp (D-206): chưa có mật khẩu và chấp thuận, chờ học viên thiết lập (FR-AUTH-04). */
    User createProvisioned(String email, String displayName, java.time.LocalDate dateOfBirth) {
        User user = users.saveAndFlush(User.provisioned(email, dateOfBirth));
        access.grantRole(user.getId(), "STUDENT", null);
        events.publishEvent(new UserCreated(user.getId(), displayName));
        return user;
    }

    /** Nhân sự tạo sẵn từ cấu hình (admin đầu tiên): không qua chấp thuận điều khoản của học viên. */
    User createStaff(String email, String passwordHash, Instant verifiedAt, String displayName, String roleCode) {
        User user = users.saveAndFlush(new User(email, passwordHash, verifiedAt));
        if (access.grantRole(user.getId(), roleCode, null) == 0) {
            throw new IllegalStateException("Không có role " + roleCode);
        }
        events.publishEvent(new UserCreated(user.getId(), displayName));
        return user;
    }
}
