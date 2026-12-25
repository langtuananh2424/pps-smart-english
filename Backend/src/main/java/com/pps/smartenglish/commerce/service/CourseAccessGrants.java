package com.pps.smartenglish.commerce.service;

import com.pps.smartenglish.commerce.domain.Enrollment;
import com.pps.smartenglish.commerce.repository.EnrollmentRepository;
import java.time.Instant;
import java.util.Optional;
import org.springframework.stereotype.Service;

/**
 * D-206 (FR-CLS-08): giáo vụ cấp quyền học một khóa tới một thời điểm. Không bao giờ rút ngắn hạn đang có
 * nên nhập lại cùng danh sách không đổi gì. Phải gọi trong transaction của nguồn gọi.
 */
@Service
public class CourseAccessGrants {

    public enum Outcome { CREATED, EXTENDED, UNCHANGED }

    private final EnrollmentRepository enrollments;

    private final BonusCourses bonus;

    CourseAccessGrants(EnrollmentRepository enrollments, BonusCourses bonus) {
        this.bonus = bonus;
        this.enrollments = enrollments;
    }

    /** Chỉ đọc, cho bước kiểm tra trước khi ghi. */
    public Outcome preview(long userId, long courseId, Instant until, Instant now) {
        return decide(enrollments.findByUserIdAndCourseId(userId, courseId), until, now);
    }

    public Outcome grantUntil(long userId, long courseId, Instant until, Instant now) {
        enrollments.lockUser(userId); // cùng khóa với mua hàng/kích hoạt để không ghi đè lẫn nhau
        Optional<Enrollment> existing = enrollments.findByUserIdAndCourseId(userId, courseId);
        Outcome outcome = decide(existing, until, now);
        switch (outcome) {
            case CREATED -> enrollments.save(new Enrollment(userId, courseId, null, now, until));
            // Cấp tay không mở kèm, nhưng khóa đang mở kèm từ khóa này gia hạn theo (FR-COM-08)
            case EXTENDED -> {
                existing.orElseThrow().extendTo(until, now);
                bonus.extend(userId, courseId, null, until, now);
            }
            case UNCHANGED -> { }
        }
        return outcome;
    }

    private static Outcome decide(Optional<Enrollment> existing, Instant until, Instant now) {
        if (existing.isEmpty()) {
            return Outcome.CREATED;
        }
        Enrollment e = existing.get();
        if (e.hasDirectAt(now) && (e.getDirectExpiry() == null || !e.getDirectExpiry().isBefore(until))) {
            return Outcome.UNCHANGED;
        }
        return Outcome.EXTENDED;
    }
}
