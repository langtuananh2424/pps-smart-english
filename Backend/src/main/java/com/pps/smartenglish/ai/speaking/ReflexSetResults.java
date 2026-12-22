package com.pps.smartenglish.ai.speaking;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.pps.smartenglish.ai.domain.AiJob;
import com.pps.smartenglish.ai.service.AiQuotaService;
import com.pps.smartenglish.ai.service.AttemptCreditSink;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * D-198: chốt điểm các câu của bộ phản xạ khi job chấm bộ xong (hoặc lỗi hẳn): ghi "đúng ý" vào kết quả từng câu và đẩy điểm vào lượt.
 * Điểm câu = trung bình (phát âm, trôi chảy, đúng ý) trên thang 0..1; chưa có "đúng ý" thì trung bình hai chỉ số còn lại.
 * Câu chỉ được chốt một lần: overall có rồi thì bỏ qua, nên kết quả đến trùng không cộng hai lần.
 */
@Component
public class ReflexSetResults {

    /** level: RIGHT, PARTIAL, WRONG. gv, dm (0..100): chỉ Clip phản xạ có (D-247); có thì điểm câu tính theo GV, DM, phát âm. */
    public record Meaning(String level, String note, Integer gv, Integer dm) {

        public Meaning(String level, String note) {
            this(level, note, null, null);
        }
    }

    private final SpeakingSubmissionRepository submissions;
    private final AttemptCreditSink sink;
    private final SpeakingProperties props;
    private final ObjectMapper mapper;
    private final Clock clock;
    private final AiQuotaService quota;

    ReflexSetResults(SpeakingSubmissionRepository submissions, AttemptCreditSink sink, SpeakingProperties props, ObjectMapper mapper, Clock clock,
                     AiQuotaService quota) {
        this.quota = quota;
        this.submissions = submissions;
        this.sink = sink;
        this.props = props;
        this.mapper = mapper;
        this.clock = clock;
    }

    /** Bản ghi mới nhất của từng câu trong lượt đã được engine chấm mà còn chờ "đúng ý" (có reflex, chưa có overall). */
    public List<SpeakingSubmission> awaiting(long attemptId) {
        Map<Long, SpeakingSubmission> latest = new LinkedHashMap<>();
        for (var s : submissions.findByAttemptIdOrderByIdAsc(attemptId)) { // id tăng dần: bản sau ghi đè bản trước
            if (SpeakingSubmission.ABANDONED.contains(s.getStatus()) && latest.containsKey(s.getQuestionId())) {
                continue;
            }
            latest.put(s.getQuestionId(), s);
        }
        return latest.values().stream().filter(ReflexSetResults::awaitingMeaning).toList();
    }

    private static boolean awaitingMeaning(SpeakingSubmission s) {
        JsonNode r = s.getResult();
        return SpeakingSubmission.GRADED.equals(s.getStatus()) && r != null && r.has("reflex") && !r.path("overall").isNumber();
    }

    /**
     * Chốt mọi câu còn chờ của lượt. meanings theo id lượt nói; câu không có trong map thì ghi missingNote (vd. "Chưa chấm vì hết lượt")
     * và tính điểm không có "đúng ý". Gọi trong transaction hoàn tất hoặc hoàn lượt của job.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void settle(long attemptId, Map<Long, Meaning> meanings, String missingNote) {
        settle(attemptId, meanings, missingNote, null);
    }

    /** Engine về muộn sau khi job chấm bộ đã xong: chỉ chốt đúng bản ghi vừa chấm, không đụng các câu khác của lượt. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void settleOne(long attemptId, long submissionId) {
        settle(attemptId, Map.of(), null, submissionId);
    }

    private void settle(long attemptId, Map<Long, Meaning> meanings, String missingNote, Long onlySubmissionId) {
        Instant now = Instant.now(clock);
        for (var s : awaiting(attemptId)) {
            if (onlySubmissionId != null && !onlySubmissionId.equals(s.getId())) {
                continue;
            }
            Meaning m = meanings.get(s.getId());
            ObjectNode result = ((ObjectNode) s.getResult()).deepCopy();
            ObjectNode reflex = (ObjectNode) result.get("reflex");
            if (m != null) {
                reflex.put("meaning", m.level());
                reflex.put("meaningNote", m.note());
                if (m.gv() != null && m.dm() != null) {
                    reflex.put("gv", m.gv());
                    reflex.put("dm", m.dm());
                }
            } else if (missingNote != null) {
                reflex.put("meaningNote", missingNote);
            }
            BigDecimal credit = m != null && m.gv() != null && m.dm() != null ? clipCredit(result, m) : credit(result, m == null ? null : m.level());
            result.put("overall", credit.doubleValue() * props.bandMax()); // credit = overall / bandMax: mọi nơi đọc overall giữ nguyên
            if (submissions.updateResult(s.getId(), result, now) == 1) {
                sink.applyCredit(attemptId, s.getQuestionId(), credit);
            }
        }
    }

    /** Hoàn lượt đã trừ của job chấm bộ khi Cam không chấm câu nào (bài giao không trừ nên không có gì để hoàn). */
    @Transactional(propagation = Propagation.MANDATORY)
    public void refundCharge(AiJob job) {
        if (job.isCharged()) {
            quota.refund(job);
        }
    }

    /** D-247 (spec mục 5.3): điểm câu Clip phản xạ = trung bình GV, DM của Cam và phát âm của engine, thang 0..1. */
    private static BigDecimal clipCredit(JsonNode result, Meaning m) {
        double sum = result.path("pronunciationScore").asDouble(0) + m.gv() / 100.0 + m.dm() / 100.0;
        return BigDecimal.valueOf(Math.max(0, Math.min(1, sum / 3))).setScale(4, RoundingMode.HALF_UP);
    }

    /** Trung bình các chỉ số có mặt: phát âm (mean 0..1), trôi chảy (band / bandMax), đúng ý (1, 0.5, 0). */
    private BigDecimal credit(JsonNode result, String level) {
        double sum = result.path("pronunciationScore").asDouble(0) + result.path("fluency").path("band").asDouble(0) / props.bandMax();
        int n = 2;
        if (level != null) {
            sum += switch (level) {
                case "RIGHT" -> 1.0;
                case "PARTIAL" -> 0.5;
                default -> 0.0;
            };
            n = 3;
        }
        return BigDecimal.valueOf(Math.max(0, Math.min(1, sum / n))).setScale(4, RoundingMode.HALF_UP);
    }
}
