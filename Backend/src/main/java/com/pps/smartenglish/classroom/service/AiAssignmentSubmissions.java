package com.pps.smartenglish.classroom.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.ai.domain.AiJob;
import com.pps.smartenglish.ai.domain.WritingSession;
import com.pps.smartenglish.ai.repository.AiJobRepository;
import com.pps.smartenglish.ai.repository.WritingSessionRepository;
import com.pps.smartenglish.ai.speaking.SpeakingSubmission;
import com.pps.smartenglish.ai.speaking.SpeakingSubmissionRepository;
import com.pps.smartenglish.classroom.domain.Assignment;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * FR-ASG-03, FR-ASG-04: bài nộp của bài giao câu Viết/Nói (D-130), đọc từ phiên viết và lượt nói. Mỗi người một bài nộp; có nhiều
 * thì lấy bài mới nhất. Phiên viết có job chấm lỗi hẳn và lượt nói UNCLEAR, FAILED không tính là đã nộp (học viên nộp lại được).
 */
@Component
class AiAssignmentSubmissions {

    static final int WRITING_MAX = 100; // scorePercent của bài Viết
    static final int SPEAKING_MAX = 9; // band tổng của bài Nói

    private final WritingSessionRepository writing;
    private final SpeakingSubmissionRepository speaking;
    private final AiJobRepository jobs;

    AiAssignmentSubmissions(WritingSessionRepository writing, SpeakingSubmissionRepository speaking, AiJobRepository jobs) {
        this.writing = writing;
        this.speaking = speaking;
        this.jobs = jobs;
    }

    /** Bài nộp mới nhất của từng người nhận, theo id bài giao rồi userId; assigns phải là bài giao câu Viết/Nói. */
    Map<Long, Map<Long, AssignmentSubmission>> latestByUser(Collection<Assignment> assigns) {
        var writingIds = ids(assigns, Assignment.WRITING);
        var speakingIds = ids(assigns, Assignment.SPEAKING);
        return latest(writingIds.isEmpty() ? List.of() : writing.findByAssignmentIdInAndStatus(writingIds, WritingSession.SUBMITTED),
                speakingIds.isEmpty() ? List.of() : speaking.findByAssignmentIdInAndStatusIn(speakingIds, SpeakingSubmission.SUBMITTED_OK));
    }

    Map<Long, AssignmentSubmission> latestByUser(Assignment a) {
        return latestByUser(List.of(a)).getOrDefault(a.getId(), Map.of());
    }

    /** Bài nộp mới nhất của một học viên, theo id bài giao. */
    Map<Long, AssignmentSubmission> latestOf(Collection<Assignment> assigns, long userId) {
        var writingIds = ids(assigns, Assignment.WRITING);
        var speakingIds = ids(assigns, Assignment.SPEAKING);
        var all = latest(writingIds.isEmpty() ? List.of() : writing.findByAssignmentIdInAndUserIdAndStatus(writingIds, userId, WritingSession.SUBMITTED),
                speakingIds.isEmpty() ? List.of() : speaking.findByAssignmentIdInAndUserIdAndStatusIn(speakingIds, userId, SpeakingSubmission.SUBMITTED_OK));
        Map<Long, AssignmentSubmission> out = new HashMap<>();
        all.forEach((assignmentId, byUser) -> out.put(assignmentId, byUser.get(userId)));
        return out;
    }

    Optional<AssignmentSubmission> latestOf(Assignment a, long userId) {
        return Optional.ofNullable(latestOf(List.of(a), userId).get(a.getId()));
    }

    /** Bài nộp có id này của bài giao, nếu đã nộp. */
    Optional<AssignmentSubmission> byId(Assignment a, long id) {
        return latestByUser(a).values().stream().filter(s -> s.id() == id).findFirst();
    }

    private static List<Long> ids(Collection<Assignment> assigns, String type) {
        return assigns.stream().filter(a -> type.equals(a.getQuestionType())).map(Assignment::getId).toList();
    }

    private Map<Long, Map<Long, AssignmentSubmission>> latest(List<WritingSession> sessions, List<SpeakingSubmission> rows) {
        Map<Long, Map<Long, AssignmentSubmission>> out = new HashMap<>();
        Map<Long, AiJob> grade = new HashMap<>();
        jobs.findAllById(sessions.stream().map(WritingSession::getGradeJobId).filter(Objects::nonNull).toList())
                .forEach(j -> grade.put(j.getId(), j));
        for (WritingSession s : sessions) {
            var j = grade.get(s.getGradeJobId());
            if (j != null && AiJob.FAILED.equals(j.getStatus())) {
                continue;
            }
            JsonNode n = j != null && AiJob.DONE.equals(j.getStatus()) ? j.getOutput().path("scorePercent") : null;
            keepNewest(out, s.getAssignmentId(), new AssignmentSubmission(s.getUserId(), s.getId(), s.getSubmittedAt(),
                    n != null && n.isNumber() ? BigDecimal.valueOf(n.asInt()) : null, WRITING_MAX));
        }
        for (SpeakingSubmission s : rows) {
            JsonNode n = s.getResult() == null ? null : s.getResult().path("overall");
            keepNewest(out, s.getAssignmentId(), new AssignmentSubmission(s.getUserId(), s.getId(), s.getSubmittedAt(),
                    n != null && n.isNumber() ? BigDecimal.valueOf(n.asDouble()) : null, SPEAKING_MAX));
        }
        return out;
    }

    private static void keepNewest(Map<Long, Map<Long, AssignmentSubmission>> out, Long assignmentId, AssignmentSubmission s) {
        out.computeIfAbsent(assignmentId, k -> new HashMap<>()).merge(s.userId(), s, (x, y) -> x.id() > y.id() ? x : y);
    }
}
