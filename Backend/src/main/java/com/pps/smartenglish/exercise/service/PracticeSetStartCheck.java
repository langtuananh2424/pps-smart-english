package com.pps.smartenglish.exercise.service;

import com.pps.smartenglish.commerce.service.EnrollmentAccess;
import com.pps.smartenglish.exercise.domain.QuestionBank;
import com.pps.smartenglish.exercise.domain.StudentAttempt;
import com.pps.smartenglish.exercise.dto.BankInfo;
import com.pps.smartenglish.exercise.repository.PracticeSetRepository;
import com.pps.smartenglish.exercise.repository.StudentAttemptRepository;
import com.pps.smartenglish.shared.error.ApiException;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * D-187: khóa của lượt đề luyện tập phải thuộc đề và học viên có quyền với khóa đó (đã mua, hoặc đề học thử).
 * Không gửi courseId thì tự chọn: khóa của lượt gần nhất trên đề này, hoặc khóa duy nhất còn quyền; còn lại 400.
 */
@Component
class PracticeSetStartCheck {

    private final PracticeSetRepository sets;
    private final EnrollmentAccess enrollments;
    private final StudentAttemptRepository attempts;

    PracticeSetStartCheck(PracticeSetRepository sets, EnrollmentAccess enrollments, StudentAttemptRepository attempts) {
        this.sets = sets;
        this.enrollments = enrollments;
        this.attempts = attempts;
    }

    /** Trả khóa dùng cho lượt. */
    long resolve(long userId, BankInfo bank, Long courseId) {
        var bankCourses = sets.courseIds(bank.id());
        if (courseId != null) {
            if (!bankCourses.contains(courseId)) {
                throw ApiException.invalid("courseId", "practice_set_course_mismatch");
            }
            if (!allowed(userId, bank, courseId)) {
                throw ApiException.of(HttpStatus.FORBIDDEN, "bank_locked");
            }
            return courseId;
        }
        var last = attempts.findFirstByUserIdAndBankIdAndCourseIdIsNotNullOrderByIdDesc(userId, bank.id()).map(StudentAttempt::getCourseId);
        if (last.isPresent() && bankCourses.contains(last.get()) && allowed(userId, bank, last.get())) {
            return last.get();
        }
        List<Long> usable = bankCourses.stream().filter(c -> allowed(userId, bank, c)).toList();
        if (usable.size() == 1) {
            return usable.get(0);
        }
        throw ApiException.of(HttpStatus.BAD_REQUEST, "practice_set_course_required");
    }

    private boolean allowed(long userId, BankInfo bank, long courseId) {
        boolean trial = bank.trial() && !QuestionBank.EXAM.equals(bank.mode()); // D-35: học thử không làm bài thi
        return trial || enrollments.hasCourseAccess(userId, courseId);
    }
}
