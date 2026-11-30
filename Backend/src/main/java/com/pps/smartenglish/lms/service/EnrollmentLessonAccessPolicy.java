package com.pps.smartenglish.lms.service;

import com.pps.smartenglish.commerce.service.EnrollmentAccess;
import com.pps.smartenglish.lms.dto.PlayableLesson;
import java.util.Objects;
import java.util.function.Predicate;
import org.springframework.stereotype.Component;

/** Bài trả phí mở khi học viên có enrollment còn hạn của Level chứa bài. */
@Component
class EnrollmentLessonAccessPolicy implements LessonAccessPolicy {

    private final EnrollmentAccess enrollments;

    EnrollmentLessonAccessPolicy(EnrollmentAccess enrollments) {
        this.enrollments = enrollments;
    }

    @Override
    public boolean allows(Long userId, PlayableLesson lesson) {
        return enrollments.hasAccess(userId, lesson.levelId());
    }

    @Override
    public Predicate<PlayableLesson> forCourse(Long userId, long courseId) {
        boolean enrolled = enrollments.hasCourseAccess(userId, courseId);
        return lesson -> enrolled && Objects.equals(lesson.courseId(), courseId);
    }
}
