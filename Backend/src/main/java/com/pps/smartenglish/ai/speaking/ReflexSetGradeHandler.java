package com.pps.smartenglish.ai.speaking;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.pps.smartenglish.ai.config.SpeakingReflexProperties;
import com.pps.smartenglish.ai.domain.AiJob;
import com.pps.smartenglish.ai.domain.AiJobKind;
import com.pps.smartenglish.ai.dto.ReflexMeaningGrades;
import com.pps.smartenglish.ai.provider.AiCall;
import com.pps.smartenglish.ai.provider.AiCallException;
import com.pps.smartenglish.ai.provider.AiGradingProvider;
import com.pps.smartenglish.ai.provider.AiJobDeferred;
import com.pps.smartenglish.ai.repository.AiJobRepository;
import com.pps.smartenglish.ai.service.Prompts;
import com.pps.smartenglish.ai.speaking.ReflexSetResults.Meaning;
import com.pps.smartenglish.ai.worker.AiJobHandler;
import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * D-198: job chấm cả bộ phản xạ, tạo lúc nộp lượt. Chờ mọi job engine của lượt xong (còn chạy thì hoãn, không tốn lượt thử, tối đa
 * deferMax), rồi gửi Cam một lần danh sách (câu hỏi, transcript) lấy "đúng ý" từng câu. input.meaning=false (hết lượt lúc nộp):
 * không gọi Cam, câu tính theo phát âm và trôi chảy. Cam chỉ nhận chữ, không nhận audio.
 */
@Component
class ReflexSetGradeHandler implements AiJobHandler {

    static final String NO_QUOTA_NOTE = "Chưa chấm vì hết lượt";
    private static final Set<String> LEVELS = Set.of("RIGHT", "PARTIAL", "WRONG");

    private final AiGradingProvider provider;
    private final Prompts prompts;
    private final AiJobRepository jobs;
    private final ReflexSetResults results;
    private final SpeakingReflexProperties props;
    private final ObjectMapper mapper;
    private final Clock clock;

    ReflexSetGradeHandler(AiGradingProvider provider, Prompts prompts, AiJobRepository jobs, ReflexSetResults results,
                          SpeakingReflexProperties props, ObjectMapper mapper, Clock clock) {
        this.provider = provider;
        this.prompts = prompts;
        this.jobs = jobs;
        this.results = results;
        this.props = props;
        this.mapper = mapper;
        this.clock = clock;
    }

    @Override
    public AiJobKind kind() {
        return AiJobKind.REFLEX_SET_GRADE;
    }

    @Override
    public Completion execute(AiJob job) throws AiCallException {
        long attemptId = job.getAttemptId();
        boolean waited = waitedTooLong(job, clock, props.deferMax());
        if (!waited && jobs.countSpeakingInFlight(attemptId) > 0) {
            throw new AiJobDeferred("Recordings of this attempt are still being graded", props.deferDelay());
        }
        var awaiting = results.awaiting(attemptId);
        if (!job.getInput().path("meaning").asBoolean(true)) {
            return new Completion(Map.of("meaning", false), null, j -> results.settle(attemptId, Map.of(), NO_QUOTA_NOTE));
        }
        if (awaiting.isEmpty()) {
            // D-48, D-198: Cam không chấm câu nào thì không tốn lượt: hoàn lượt đã trừ lúc nộp
            return new Completion(Map.of("graded", 0), null, j -> {
                results.settle(attemptId, Map.of(), null);
                results.refundCharge(j);
            });
        }
        ArrayNode items = mapper.createArrayNode();
        Set<Long> expected = new HashSet<>();
        for (var s : awaiting) {
            var question = s.getJobId() == null ? "" : jobs.findById(s.getJobId()).map(j -> j.getInput().path("prompt").asText()).orElse("");
            items.addObject().put("id", s.getId()).put("question", question).put("answer", s.getResult().path("transcript").asText());
            expected.add(s.getId());
        }
        var result = provider.complete(new AiCall<>(prompts.reflexMeaning(), "Các mục cần đánh giá:\n===\n" + items + "\n===\n",
                ReflexMeaningGrades.class, props.meaningMaxTokens()));
        Map<Long, Meaning> meanings = new HashMap<>();
        var graded = result.data().items();
        if (graded != null) {
            for (var g : graded) {
                if (expected.contains(g.id()) && g.level() != null && LEVELS.contains(g.level())) {
                    meanings.put(g.id(), new Meaning(g.level(), g.note() == null ? "" : g.note()));
                }
            }
        }
        if (meanings.size() != expected.size()) { // thiếu id hoặc sai mức thì thử lại thay vì ghi điểm lệch (id thừa bị bỏ qua)
            throw new AiCallException(true, "Meaning grading result has missing or wrong ids", result.usage(), null);
        }
        return new Completion(result.data(), result.usage(), j -> results.settle(attemptId, meanings, null));
    }

    /**
     * Quá deferMax kể từ lúc xếp job. Tính theo cả created_at (Hibernate, giờ hệ thống) lẫn mốc queuedAt do code ghi bằng Clock,
     * để Clock giả chạy đúng dù lệch với giờ hệ thống.
     */
    static boolean waitedTooLong(AiJob job, Clock clock, java.time.Duration deferMax) {
        Instant now = Instant.now(clock);
        if (job.getCreatedAt() != null && now.isAfter(job.getCreatedAt().plus(deferMax))) {
            return true;
        }
        String queued = job.getInput().path("queuedAt").asText(null);
        return queued != null && now.isAfter(Instant.parse(queued).plus(deferMax));
    }
}
