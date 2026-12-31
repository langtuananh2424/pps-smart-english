package com.pps.smartenglish.exercise.service;

import com.pps.smartenglish.ai.service.AttemptLinks;
import com.pps.smartenglish.exercise.repository.AttemptQuestionRepository;
import com.pps.smartenglish.exercise.repository.QuestionRepository;
import com.pps.smartenglish.exercise.repository.StudentAttemptRepository;
import com.pps.smartenglish.shared.error.ApiException;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/** D-145: kiểm lượt trước khi gắn phiên Viết/Nói vào. */
@Component
class AttemptLinkChecker implements AttemptLinks {

    private final StudentAttemptRepository attempts;
    private final QuestionRepository questions;
    private final AttemptQuestionRepository extra;

    AttemptLinkChecker(StudentAttemptRepository attempts, QuestionRepository questions, AttemptQuestionRepository extra) {
        this.extra = extra;
        this.attempts = attempts;
        this.questions = questions;
    }

    @Override
    public void requireOwned(long userId, long attemptId) {
        if (attempts.findByIdAndUserId(attemptId, userId).isEmpty()) {
            throw ApiException.of(HttpStatus.NOT_FOUND, "attempt_not_found");
        }
    }

    @Override
    public boolean isOpen(Long attemptId) {
        return attemptId != null && attempts.findById(attemptId).map(a -> a.getSubmittedAt() == null).orElse(false);
    }

    @Override
    public void requireAttemptOpen(Long attemptId) {
        if (attemptId != null && !isOpen(attemptId)) {
            throw ApiException.of(HttpStatus.CONFLICT, "attempt_already_submitted");
        }
    }

    @Override
    public Long openAttemptForQuestion(long userId, long questionId) {
        return questions.findById(questionId)
                .flatMap(q -> attempts.findFirstByUserIdAndBankIdAndSubmittedAtIsNullOrderByIdDesc(userId, q.getBankId()))
                .map(a -> a.getId()).or(() -> extra.openAttemptOf(userId, questionId)).orElse(null); // D-152: cả lượt Luyện thêm đang mở
    }

    @Override
    public Set<Long> openAmong(Collection<Long> attemptIds) {
        return attemptIds.isEmpty() ? Set.of() : attempts.findAllById(attemptIds).stream()
                .filter(a -> a.getSubmittedAt() == null).map(a -> a.getId()).collect(Collectors.toSet());
    }

    @Override
    public Set<Long> questionsInOpenAttempts(long userId, Collection<Long> questionIds) {
        if (questionIds.isEmpty()) {
            return Set.of();
        }
        Set<Long> open = new HashSet<>(attempts.questionsInOpenBankAttempts(userId, questionIds));
        open.addAll(extra.questionsInOpenAttempts(userId, questionIds)); // D-152: cả lượt Luyện thêm đang mở
        return open;
    }

    @Override
    public void requireNotInOpenAttempt(long userId, long questionId) {
        Long open = openAttemptForQuestion(userId, questionId);
        if (open != null) {
            Long bankId = questions.findById(questionId).map(q -> q.getBankId()).orElse(null);
            throw ApiException.of(HttpStatus.CONFLICT, "question_in_open_attempt").details(java.util.Map.of("attemptId", open, "bankId", bankId));
        }
    }

    @Override
    public boolean isAssigned(Long attemptId) {
        return attemptId != null && attempts.findById(attemptId).map(a -> a.getAssignmentId() != null).orElse(false);
    }

    @Override
    public void lockAttempt(Long attemptId) {
        if (attemptId != null) {
            attempts.lockRow(attemptId);
        }
    }

    @Override
    public void requireOpenLocked(Long attemptId) {
        if (attemptId != null && attempts.lockIfOpen(attemptId).isEmpty()) {
            throw ApiException.of(HttpStatus.CONFLICT, "attempt_already_submitted");
        }
    }

    @Override
    public void requireOpen(long userId, long attemptId, long questionId) {
        var a = attempts.findByIdAndUserId(attemptId, userId) // lượt người khác coi như không có
                .orElseThrow(() -> ApiException.of(HttpStatus.NOT_FOUND, "attempt_not_found"));
        if (a.getSubmittedAt() != null) {
            throw ApiException.of(HttpStatus.CONFLICT, "attempt_already_submitted");
        }
        boolean inAttempt = a.hasOwnQuestions() ? extra.contains(attemptId, questionId)
                : questions.findById(questionId).map(q -> q.getBankId().equals(a.getBankId())).orElse(false);
        if (!inAttempt) {
            throw ApiException.invalid("attemptId", "question_not_in_attempt_bank");
        }
    }
}
