package com.pps.smartenglish.exercise.service;

import com.pps.smartenglish.exercise.domain.Question;
import com.pps.smartenglish.exercise.domain.QuestionBank;
import com.pps.smartenglish.exercise.domain.QuestionGroup;
import com.pps.smartenglish.exercise.domain.StudentAttempt;
import com.pps.smartenglish.exercise.repository.AttemptQuestionRepository;
import com.pps.smartenglish.exercise.repository.QuestionGroupRepository;
import com.pps.smartenglish.exercise.repository.QuestionRepository;
import com.pps.smartenglish.exercise.repository.StudentAttemptRepository;
import com.pps.smartenglish.shared.error.ApiException;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * D-210, D-224, FR-EX-10: nộp (và làm lại) một số part của lượt Luyện ép. Lưu lượt mới kèm danh sách câu của các part đã chọn (attempt_questions,
 * như lượt Luyện thêm). Gọi sau mọi kiểm tra quyền, khóa và lượt mở sẵn có của đường bắt đầu lượt.
 */
@Component
class PartRetry {

    private final StudentAttemptRepository attempts;
    private final QuestionRepository questions;
    private final QuestionGroupRepository groups;
    private final AttemptQuestionRepository attemptQuestions;

    PartRetry(StudentAttemptRepository attempts, QuestionRepository questions, QuestionGroupRepository groups,
              AttemptQuestionRepository attemptQuestions) {
        this.attempts = attempts;
        this.questions = questions;
        this.groups = groups;
        this.attemptQuestions = attemptQuestions;
    }

    /** Lưu lượt. partIds null = cả bài. Chọn hết mọi câu của bộ thì cũng là lượt cả bài, không ghi danh sách riêng. */
    StudentAttempt save(StudentAttempt attempt, List<Long> partIds) {
        if (partIds == null) {
            return attempts.save(attempt);
        }
        if (!attempt.isCountOnly() || QuestionBank.EXAM.equals(attempt.getMode())) { // Thi không lách số lượt bằng cách nộp từng phần
            throw new ApiException(HttpStatus.CONFLICT, "part_retry_not_available", "Chỉ bài Luyện ép (không phải Thi) mới nộp theo phần");
        }
        Map<Long, QuestionGroup> byId = groups.findByBankIdOrderBySortOrderAscIdAsc(attempt.getBankId()).stream()
                .collect(Collectors.toMap(QuestionGroup::getId, g -> g));
        List<Question> active = questions.findActiveByBankId(attempt.getBankId()); // đúng thứ tự của bộ
        Set<Long> known = active.stream().map(q -> partOf(q, byId)).filter(java.util.Objects::nonNull).collect(Collectors.toSet());
        Set<Long> wanted = new LinkedHashSet<>(partIds); // trùng id thì gộp
        if (!known.containsAll(wanted)) {
            throw ApiException.validation("partIds", "Có phần không thuộc bài này hoặc đã hết câu");
        }
        List<Long> picked = active.stream().filter(q -> wanted.contains(partOf(q, byId))).map(Question::getId).toList();
        if (picked.size() == active.size()) {
            return attempts.save(attempt);
        }
        // D-224: nộp theo phần cần từ 2 phần trở lên và mọi câu đều thuộc phần, nếu không thì chỉ nộp một lần
        // bộ video phải đạt mọi video trong một lượt (D-159) nên cũng nộp một lần
        if (known.size() < 2 || byId.values().stream().anyMatch(QuestionGroup::hasVideo) || active.stream().anyMatch(q -> partOf(q, byId) == null)) {
            throw new ApiException(HttpStatus.CONFLICT, "part_retry_not_available", "Bài này nộp một lần, không nộp theo phần");
        }
        var saved = attempts.save(attempt.asPartRetry());
        attemptQuestions.add(saved.getId(), picked);
        return saved;
    }

    /** Phần cấp trên của câu (D-182); null nếu câu không thuộc nhóm nào. */
    private static Long partOf(Question q, Map<Long, QuestionGroup> byId) {
        QuestionGroup g = q.getGroupId() == null ? null : byId.get(q.getGroupId());
        return g == null ? null : g.getPartId() != null ? g.getPartId() : g.getId();
    }
}
