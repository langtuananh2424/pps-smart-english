package com.pps.smartenglish.ai.service;

import com.pps.smartenglish.ai.config.VideoReflexProperties;
import com.pps.smartenglish.ai.speaking.SpeakingResult.Criterion;
import com.pps.smartenglish.ai.speaking.SpeakingSubmission;
import com.pps.smartenglish.ai.speaking.SpeakingSubmissionRepository;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * D-177: Đạt/Chưa đạt từng câu Video phản xạ của một lượt đã nộp. Đạt khi điểm Nói của bản ghi mới nhất (bản được tính điểm,
 * D-145) từ app.video-reflex.question-pass-pct trở lên; hết lượt ghi mà chưa đạt thì exhausted. Chỉ gọi khi điểm lượt đã chốt (D-147).
 */
@Service
public class ReflexOutcomes {

    private static final List<String> COUNTED = List.of(SpeakingSubmission.GRADING, SpeakingSubmission.GRADED, SpeakingSubmission.UNCLEAR);

    /** scorePercent null khi chưa có bản ghi nào chấm được; criteria theo thứ tự GV, DM, P. */
    public record Outcome(Integer scorePercent, boolean passed, boolean exhausted, List<Criterion> criteria) {}

    private final SpeakingSubmissionRepository speaking;
    private final VideoReflexProperties props;

    ReflexOutcomes(SpeakingSubmissionRepository speaking, VideoReflexProperties props) {
        this.speaking = speaking;
        this.props = props;
    }

    /** Mỗi câu trong questionIds có một dòng (kể cả câu chưa ghi âm lần nào: chưa đạt). Một truy vấn cho cả lượt. */
    @Transactional(readOnly = true)
    public Map<Long, Outcome> byQuestion(long attemptId, Collection<Long> questionIds) {
        Map<Long, SpeakingSubmission> latest = new HashMap<>();
        Map<Long, Integer> used = new HashMap<>();
        for (var s : speaking.findByAttemptIdOrderByIdAsc(attemptId)) { // id tăng dần: bản sau ghi đè bản trước
            if (SpeakingSubmission.ABANDONED.contains(s.getStatus()) && latest.containsKey(s.getQuestionId())) {
                continue; // cùng quy tắc với AttemptAiScores: bản bỏ dở không đè bản đã nộp
            }
            latest.put(s.getQuestionId(), s);
            if (COUNTED.contains(s.getStatus())) {
                used.merge(s.getQuestionId(), 1, Integer::sum);
            }
        }
        Map<Long, Outcome> out = new HashMap<>();
        for (long id : questionIds) {
            out.put(id, outcome(latest.get(id), used.getOrDefault(id, 0)));
        }
        return out;
    }

    private Outcome outcome(SpeakingSubmission s, int used) {
        var r = s == null || !SpeakingSubmission.GRADED.equals(s.getStatus()) ? null : s.getResult();
        Integer percent = r != null && r.path("scorePercent").isIntegralNumber() ? r.path("scorePercent").asInt() : null;
        boolean passed = percent != null && percent >= props.questionPassPct();
        List<Criterion> criteria = new ArrayList<>();
        if (percent != null) {
            r.path("criteria").forEach(c -> criteria.add(new Criterion(c.path("code").asText(), c.path("name").asText(), c.path("percent").asInt())));
        }
        return new Outcome(percent, passed, !passed && used >= props.maxRecordings(), criteria);
    }
}
