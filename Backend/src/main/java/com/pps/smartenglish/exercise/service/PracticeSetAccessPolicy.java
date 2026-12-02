package com.pps.smartenglish.exercise.service;

import com.pps.smartenglish.commerce.service.EnrollmentAccess;
import com.pps.smartenglish.exercise.dto.BankInfo;
import com.pps.smartenglish.exercise.repository.PracticeSetRepository;
import org.springframework.stereotype.Component;

/** D-187: đề luyện tập mở khi học viên có enrollment ACTIVE của một khóa mà đề gắn tới; học thử do TrialBankAccessPolicy. */
@Component
class PracticeSetAccessPolicy implements BankAccessPolicy {

    private final EnrollmentAccess enrollments;
    private final PracticeSetRepository sets;

    PracticeSetAccessPolicy(EnrollmentAccess enrollments, PracticeSetRepository sets) {
        this.enrollments = enrollments;
        this.sets = sets;
    }

    @Override
    public boolean allows(Long userId, BankInfo bank) {
        return bank.practiceSet() && sets.courseIds(bank.id()).stream().anyMatch(c -> enrollments.hasCourseAccess(userId, c));
    }
}
