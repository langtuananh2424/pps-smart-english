package com.pps.smartenglish.exercise.service;

import com.pps.smartenglish.exercise.domain.StudentAttempt;
import com.pps.smartenglish.exercise.repository.QuestionBankRepository;
import com.pps.smartenglish.exercise.repository.StudentAttemptRepository;
import org.springframework.stereotype.Component;

/** Khóa để trừ lượt AI của một câu: khóa chứa topic của bộ; câu của đề luyện tập (không topic) thì khóa lưu trên lượt (D-187). */
@Component
class BankCourses {

    private final QuestionBankRepository banks;
    private final StudentAttemptRepository attempts;

    BankCourses(QuestionBankRepository banks, StudentAttemptRepository attempts) {
        this.banks = banks;
        this.attempts = attempts;
    }

    Long of(long bankId, Long attemptId) {
        return banks.findCourseId(bankId)
                .or(() -> attemptId == null ? java.util.Optional.empty() : attempts.findById(attemptId).map(StudentAttempt::getCourseId))
                .orElse(null);
    }

    /** Câu của đề luyện tập chỉ chấm trong lượt (khóa trừ lượt lấy từ lượt). */
    void requireAttemptIfPracticeSet(long bankId, Long attemptId) {
        if (attemptId == null && banks.findById(bankId).filter(com.pps.smartenglish.exercise.domain.QuestionBank::isPracticeSet).isPresent()) {
            throw new com.pps.smartenglish.shared.error.ApiException(org.springframework.http.HttpStatus.CONFLICT, "practice_set_attempt_required",
                    "Câu này chỉ làm trong lượt của đề luyện tập.");
        }
    }
}
