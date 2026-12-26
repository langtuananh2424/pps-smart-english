package com.pps.smartenglish.commerce.service;

import com.pps.smartenglish.commerce.domain.BonusGrant;
import com.pps.smartenglish.commerce.domain.Enrollment;
import com.pps.smartenglish.commerce.repository.BonusGrantRepository;
import com.pps.smartenglish.commerce.repository.EnrollmentRepository;
import java.time.Instant;
import java.util.Collection;
import org.springframework.stereotype.Component;

/** FR-COM-08: quyền mở kèm đi theo hạn khóa chính. Gọi trong transaction đã khóa dòng user. */
@Component
class BonusCourses {

    private final BonusGrantRepository grants;
    private final EnrollmentRepository enrollments;

    BonusCourses(BonusGrantRepository grants, EnrollmentRepository enrollments) {
        this.grants = grants;
        this.enrollments = enrollments;
    }

    /** Khóa chính được gia hạn: khóa đang mở kèm từ nó gia hạn theo, kể cả gói mới không còn kèm. */
    void extend(long userId, long mainCourseId, Long orderId, Instant until, Instant now) {
        grants.findByUserIdAndMainCourseId(userId, mainCourseId).stream().filter(g -> g.isActiveAt(now)).forEach(g -> {
            g.extend(until);
            apply(userId, g.getCourseId(), orderId, until, now);
        });
    }

    void open(long userId, long mainCourseId, Collection<Long> courseIds, Long orderId, Instant until, Instant now) {
        for (long courseId : courseIds) {
            grants.findByUserIdAndCourseIdAndMainCourseId(userId, courseId, mainCourseId).ifPresentOrElse(
                    g -> g.extend(until),
                    () -> grants.save(new BonusGrant(userId, courseId, mainCourseId, until)));
            apply(userId, courseId, orderId, until, now);
        }
    }

    private void apply(long userId, long courseId, Long orderId, Instant until, Instant now) {
        enrollments.findByUserIdAndCourseId(userId, courseId).ifPresentOrElse(
                e -> e.extendByBonus(until, now),
                () -> enrollments.save(Enrollment.bonus(userId, courseId, orderId, now, until)));
    }
}
