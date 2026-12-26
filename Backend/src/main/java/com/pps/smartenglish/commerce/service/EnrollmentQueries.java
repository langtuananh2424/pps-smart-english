package com.pps.smartenglish.commerce.service;

import com.pps.smartenglish.commerce.api.EnrolledCourse;
import com.pps.smartenglish.commerce.api.EnrollmentReader;
import com.pps.smartenglish.commerce.repository.EnrollmentRepository;
import java.time.Instant;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
class EnrollmentQueries implements EnrollmentReader {

    private final EnrollmentRepository enrollments;

    EnrollmentQueries(EnrollmentRepository enrollments) {
        this.enrollments = enrollments;
    }

    @Override
    public List<EnrolledCourse> myCourses(long userId) {
        return enrollments.coursesOfUser(userId);
    }

    @Override
    public List<EnrolledCourse> expiring(long userId, Instant now, Instant until) {
        return enrollments.expiringCoursesOfUser(userId, now, until);
    }
}
