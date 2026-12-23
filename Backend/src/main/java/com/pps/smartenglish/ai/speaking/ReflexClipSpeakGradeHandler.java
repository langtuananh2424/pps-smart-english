package com.pps.smartenglish.ai.speaking;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.pps.smartenglish.ai.config.ReflexClipProperties;
import com.pps.smartenglish.ai.config.SpeakingReflexProperties;
import com.pps.smartenglish.ai.domain.AiJob;
import com.pps.smartenglish.ai.domain.AiJobKind;
import com.pps.smartenglish.ai.dto.ReflexClipSpeakGrades;
import com.pps.smartenglish.ai.provider.AiCall;
import com.pps.smartenglish.ai.provider.AiCallException;
import com.pps.smartenglish.ai.provider.AiGradingProvider;
import com.pps.smartenglish.ai.provider.AiJobDeferred;
import com.pps.smartenglish.ai.reflexclip.ReflexClipAnswer;
import com.pps.smartenglish.ai.reflexclip.ReflexClipAnswerRepository;
import com.pps.smartenglish.ai.reflexclip.ReflexClipQuestionSource;
import com.pps.smartenglish.ai.repository.AiJobRepository;
import com.pps.smartenglish.ai.service.Prompts;
import com.pps.smartenglish.ai.speaking.ReflexSetResults.Meaning;
import com.pps.smartenglish.ai.worker.AiJobHandler;
import java.time.Clock;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * D-248 (spec mục 5.3): job chấm cả bước nói của Clip phản xạ, tạo lúc nộp lượt. Như job chấm bộ phản xạ nói (D-198): chờ mọi job engine
 * của lượt, rồi gửi Cam một lần danh sách (câu hỏi, câu mẫu, câu đã viết ở bước 1, bản chép lời); Cam trả đúng ý, GV, DM từng câu,
 * điểm câu = trung bình GV, DM và phát âm của engine. input.meaning=false (hết lượt lúc nộp): không gọi Cam.
 */
@Component
class ReflexClipSpeakGradeHandler implements AiJobHandler {

    private static final Set<String> LEVELS = Set.of("RIGHT", "PARTIAL", "WRONG");

    private final AiGradingProvider provider;
    private final Prompts prompts;
    private final AiJobRepository jobs;
    private final ReflexSetResults results;
    private final ReflexClipQuestionSource questions;
    private final ReflexClipAnswerRepository written;
    private final SpeakingReflexProperties reflexProps;
    private final ReflexClipProperties props;
    private final ObjectMapper mapper;
    private final Clock clock;

    ReflexClipSpeakGradeHandler(AiGradingProvider provider, Prompts prompts, AiJobRepository jobs, ReflexSetResults results,
                                ReflexClipQuestionSource questions, ReflexClipAnswerRepository written, SpeakingReflexProperties reflexProps,
                                ReflexClipProperties props, ObjectMapper mapper, Clock clock) {
        this.provider = provider;
        this.prompts = prompts;
        this.jobs = jobs;
        this.results = results;
        this.questions = questions;
        this.written = written;
        this.reflexProps = reflexProps;
        this.props = props;
        this.mapper = mapper;
        this.clock = clock;
    }

    @Override
    public AiJobKind kind() {
        return AiJobKind.REFLEX_CLIP_SPEAK_GRADE;
    }

    @Override
    public Completion execute(AiJob job) throws AiCallException {
        long attemptId = job.getAttemptId();
        boolean waited = ReflexSetGradeHandler.waitedTooLong(job, clock, reflexProps.deferMax());
        if (!waited && jobs.countSpeakingInFlight(attemptId) > 0) {
            throw new AiJobDeferred("Recordings of this attempt are still being graded", reflexProps.deferDelay());
        }
        var awaiting = results.awaiting(attemptId);
        if (!job.getInput().path("meaning").asBoolean(true)) {
            return new Completion(Map.of("meaning", false), null, j -> results.settle(attemptId, Map.of(), ReflexSetGradeHandler.NO_QUOTA_NOTE));
        }
        if (awaiting.isEmpty()) { // Cam không chấm câu nào thì hoàn lượt đã trừ lúc nộp (D-48, D-198)
            return new Completion(Map.of("graded", 0), null, j -> {
                results.settle(attemptId, Map.of(), null);
                results.refundCharge(j);
            });
        }
        Map<Long, String> samples = new HashMap<>();
        questions.questions(attemptId).forEach(q -> samples.put(q.id(), q.sampleAnswer()));
        Map<Long, String> wrote = new HashMap<>();
        for (ReflexClipAnswer a : written.findByAttemptIdOrderByRoundAscIdAsc(attemptId)) { // vòng sau ghi đè vòng trước
            wrote.put(a.getQuestionId(), a.getAnswerText());
        }
        ArrayNode items = mapper.createArrayNode();
        Set<Long> expected = new HashSet<>();
        for (var s : awaiting) {
            var question = s.getJobId() == null ? "" : jobs.findById(s.getJobId()).map(j -> j.getInput().path("prompt").asText()).orElse("");
            var item = items.addObject().put("id", s.getId()).put("question", question)
                    .put("written", wrote.getOrDefault(s.getQuestionId(), "")).put("answer", s.getResult().path("transcript").asText());
            if (samples.get(s.getQuestionId()) != null) {
                item.put("sampleAnswer", samples.get(s.getQuestionId()));
            }
            expected.add(s.getId());
        }
        var result = provider.complete(new AiCall<>(prompts.reflexClipSpeak(), "Các mục cần đánh giá:\n===\n" + items + "\n===\n",
                ReflexClipSpeakGrades.class, props.speakMaxTokens()));
        Map<Long, Meaning> meanings = new HashMap<>();
        if (result.data().items() != null) {
            for (var g : result.data().items()) {
                if (expected.contains(g.id()) && g.level() != null && LEVELS.contains(g.level())) {
                    meanings.put(g.id(), new Meaning(g.level(), g.note() == null ? "" : g.note(), clamp(g.gv()), clamp(g.dm())));
                }
            }
        }
        if (meanings.size() != expected.size()) { // thiếu id hoặc sai mức thì thử lại thay vì ghi điểm lệch
            throw new AiCallException(true, "Clip grading result has missing or wrong ids", result.usage(), null);
        }
        return new Completion(result.data(), result.usage(), j -> results.settle(attemptId, meanings, null));
    }

    private static int clamp(int v) {
        return Math.max(0, Math.min(100, v));
    }
}
