package com.pps.smartenglish.exercise.listening;

import com.pps.smartenglish.exercise.content.RichText;
import com.pps.smartenglish.exercise.domain.Question;
import com.pps.smartenglish.exercise.domain.QuestionGroup;
import com.pps.smartenglish.exercise.listening.ListeningDtos.ScriptView;
import com.pps.smartenglish.exercise.listening.ListeningStatsRepository.WrongCount;
import com.pps.smartenglish.exercise.repository.QuestionGroupRepository;
import com.pps.smartenglish.exercise.repository.QuestionRepository;
import com.pps.smartenglish.exercise.repository.StudentAttemptRepository;
import com.pps.smartenglish.shared.error.ApiException;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * FR-EX-10, D-136: học viên chọn một câu sai nhiều để xem script. Script chỉ ra từ đây, không nằm trong đề hay kết quả thường.
 * Điều kiện kiểm ở máy chủ: lượt Luyện ép đã nộp, đã đủ N lượt, và câu nằm trong danh sách câu sai nhiều của lượt đó.
 */
@Service
public class ScriptService {

    private final StudentAttemptRepository attempts;
    private final QuestionRepository questions;
    private final QuestionGroupRepository groups;
    private final ForcedRules rules;
    private final ForcedResultService results;
    private final ListeningStatsRepository stats;
    private final RichText rich;
    private final Clock clock;

    ScriptService(StudentAttemptRepository attempts, QuestionRepository questions, QuestionGroupRepository groups, ForcedRules rules,
                  ForcedResultService results, ListeningStatsRepository stats, RichText rich, Clock clock) {
        this.attempts = attempts;
        this.questions = questions;
        this.groups = groups;
        this.rules = rules;
        this.results = results;
        this.stats = stats;
        this.rich = rich;
        this.clock = clock;
    }

    /** Không @Transactional bao ngoài: lần ghi script_views thua cuộc đua (unique) không được làm hỏng transaction của lần đọc. */
    public ScriptView view(long userId, long attemptId, long questionId) {
        var a = attempts.findByIdAndUserId(attemptId, userId)
                .orElseThrow(() -> ApiException.of(HttpStatus.NOT_FOUND, "attempt_not_found"));
        if (a.getSubmittedAt() == null) {
            throw ApiException.of(HttpStatus.CONFLICT, "attempt_not_submitted").message("script_requires_submission");
        }
        if (!a.isCountOnly()) {
            throw ApiException.of(HttpStatus.CONFLICT, "script_not_available");
        }
        Question q = questions.findById(questionId).filter(x -> a.getBankId().equals(x.getBankId()) && x.getArchivedAt() == null)
                .orElseThrow(() -> ApiException.of(HttpStatus.NOT_FOUND, "question_not_found"));
        var rule = rules.forAttempt(a);
        List<WrongCount> hard = results.hardQuestions(a, rule).orElseThrow(() -> ApiException.of(HttpStatus.FORBIDDEN, "script_locked", rule.hintEveryN()));
        if (hard.stream().noneMatch(w -> w.questionId() == questionId)) {
            throw ApiException.of(HttpStatus.FORBIDDEN, "script_not_hard", rule.wrongThreshold());
        }
        ScriptView out = scriptOf(q);
        try {
            stats.recordScriptView(userId, questionId, attemptId, Instant.now(clock));
        } catch (DataIntegrityViolationException e) {
            // hai lần xem đồng thời: đã có dòng của lượt này, không cần ghi lại
        }
        return out;
    }

    /** Script riêng của câu trước, không có thì script của nhóm (đã dựng HTML). */
    private ScriptView scriptOf(Question q) {
        if (q.getTranscriptExcerpt() != null && !q.getTranscriptExcerpt().isBlank()) {
            return new ScriptView(q.getId(), q.getTranscriptExcerpt(), null);
        }
        QuestionGroup g = q.getGroupId() == null ? null : groups.findById(q.getGroupId()).orElse(null);
        if (g != null && g.getPartId() != null) { // D-182: nhóm con không mang script riêng, lấy của Phần
            g = groups.findById(g.getPartId()).orElse(null);
        }
        if (g == null || g.getTranscriptHtml() == null) {
            throw ApiException.of(HttpStatus.NOT_FOUND, "script_not_found");
        }
        return new ScriptView(q.getId(), null, rich.render(List.of(g.getTranscriptHtml())).get(g.getTranscriptHtml()));
    }
}
