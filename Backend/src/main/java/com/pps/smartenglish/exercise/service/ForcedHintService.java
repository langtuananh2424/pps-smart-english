package com.pps.smartenglish.exercise.service;

import com.pps.smartenglish.exercise.domain.QuestionBank;
import com.pps.smartenglish.exercise.domain.QuestionHint;
import com.pps.smartenglish.exercise.listening.ForcedRules;
import com.pps.smartenglish.exercise.listening.ListeningDtos.ForcedHints;
import com.pps.smartenglish.exercise.listening.ListeningStatsRepository;
import com.pps.smartenglish.exercise.repository.QuestionGroupRepository;
import com.pps.smartenglish.exercise.repository.QuestionHintRepository;
import com.pps.smartenglish.exercise.repository.StudentAttemptRepository;
import com.pps.smartenglish.shared.error.ApiException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * D-222: gợi ý soạn sẵn của Cam cho bài Đọc (part không audio). Gom gợi ý đầu tiên của các câu của lượt đang mở mà học viên đã sai từ
 * wrongThreshold lần; trả chữ đã gộp trùng và sắp theo nội dung, KHÔNG kèm mã câu, số câu hay số lần sai nên không chỉ ra câu cụ thể.
 */
@Service
public class ForcedHintService {

    private static final ForcedHints EMPTY = new ForcedHints(List.of());

    private final StudentAttemptRepository attempts;
    private final AttemptModes modes;
    private final QuestionLoader loader;
    private final ForcedRules rules;
    private final ListeningStatsRepository stats;
    private final QuestionGroupRepository groups;
    private final QuestionHintRepository hints;

    ForcedHintService(StudentAttemptRepository attempts, AttemptModes modes, QuestionLoader loader, ForcedRules rules,
                      ListeningStatsRepository stats, QuestionGroupRepository groups, QuestionHintRepository hints) {
        this.attempts = attempts;
        this.modes = modes;
        this.loader = loader;
        this.rules = rules;
        this.stats = stats;
        this.groups = groups;
        this.hints = hints;
    }

    @Transactional(readOnly = true)
    public ForcedHints of(long userId, long attemptId) {
        var a = attempts.findByIdAndUserId(attemptId, userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "attempt_not_found", "Không tìm thấy lượt làm bài"));
        if (a.getSubmittedAt() != null || !a.isCountOnly() || QuestionBank.EXAM.equals(modes.of(a))) {
            return EMPTY;
        }
        Set<Long> inAttempt = loader.load(a).questions().stream().map(q -> q.getId()).collect(Collectors.toSet());
        Set<Long> audioParts = groups.findByBankIdOrderBySortOrderAscIdAsc(a.getBankId()).stream()
                .filter(g -> g.getAudioAssetId() != null).map(g -> g.getPartId() != null ? g.getPartId() : g.getId()).collect(Collectors.toSet());
        var hard = stats.hardQuestions(userId, a.getBankId(), a.getAssignmentId(), a.getId(), rules.forAttempt(a).wrongThreshold()).stream()
                .filter(w -> w.partId() != null && !audioParts.contains(w.partId()) && inAttempt.contains(w.questionId()))
                .map(w -> w.questionId()).collect(Collectors.toSet());
        if (hard.isEmpty()) {
            return EMPTY;
        }
        Map<Long, String> first = new HashMap<>(); // gợi ý đầu theo sort_order của mỗi câu
        for (QuestionHint h : hints.findByQuestionIdInOrderBySortOrderAscIdAsc(hard)) {
            if (h.getContent() != null && !h.getContent().isBlank()) {
                first.putIfAbsent(h.getQuestionId(), h.getContent().strip());
            }
        }
        return new ForcedHints(first.values().stream().distinct().sorted().toList());
    }
}
