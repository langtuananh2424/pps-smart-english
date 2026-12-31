package com.pps.smartenglish.ai.speaking;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pps.smartenglish.ai.domain.AiJob;
import com.pps.smartenglish.ai.domain.AiJobKind;
import com.pps.smartenglish.ai.config.SpeakingReflexProperties;
import com.pps.smartenglish.ai.provider.AiCallException;
import com.pps.smartenglish.ai.provider.AiGradingProvider;
import com.pps.smartenglish.ai.provider.AiJobDeferred;
import com.pps.smartenglish.ai.provider.AiUsage;
import com.pps.smartenglish.ai.service.AiAutoRetry;
import com.pps.smartenglish.ai.service.AiQuotaService;
import com.pps.smartenglish.ai.service.AttemptAiScores;
import com.pps.smartenglish.ai.service.AttemptLinks;
import com.pps.smartenglish.ai.speaking.EngineModels.Audio;
import com.pps.smartenglish.ai.speaking.EngineModels.Transcript;
import com.pps.smartenglish.ai.worker.AiJobHandler;
import com.pps.smartenglish.shared.storage.ObjectStorage;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * FR-AI-03 / D-48: engine chép lời → chặn bản ghi không rõ (hoàn lượt) → engine chấm phát âm → strategy theo loại câu chấm
 * (Nói thường: band IELTS; Video phản xạ: GV, DM, P theo %, D-177). Chạy NGOÀI transaction; chỉ effects chạy trong transaction hoàn tất job.
 */
@Component
class SpeakingGradeHandler implements AiJobHandler {

    private final SpeakingEngineClient engine;
    private final AiGradingProvider provider;
    private final List<SpeakingGradingStrategy> strategies;
    private final SpeakingScorer scorer;
    private final ObjectStorage storage;
    private final SpeakingSubmissionRepository submissions;
    private final AiQuotaService quota;
    private final ObjectMapper mapper;
    private final AttemptAiScores scores;
    private final AttemptLinks attempts;
    private final AiAutoRetry autoRetry;
    private final SpeakingReflexProperties reflexProps;
    private final Clock clock;
    private final Duration maxEngineTime;

    SpeakingGradeHandler(SpeakingEngineClient engine, AiGradingProvider provider, List<SpeakingGradingStrategy> strategies, SpeakingScorer scorer,
                         ObjectStorage storage, SpeakingSubmissionRepository submissions, AiQuotaService quota,
                         ObjectMapper mapper, AttemptAiScores scores, AttemptLinks attempts, AiAutoRetry autoRetry, SpeakingReflexProperties reflexProps, Clock clock,
                         SpeakingProperties props) {
        // chép lời và chấm phát âm: hai lời gọi engine, cộng thời gian chờ chỗ
        this.maxEngineTime = props.slotWait().plus(props.connectTimeout().plus(props.readTimeout()).multipliedBy(2));
        this.reflexProps = reflexProps;
        this.attempts = attempts;
        this.scores = scores;
        this.autoRetry = autoRetry;
        this.engine = engine;
        this.provider = provider;
        this.strategies = strategies;
        this.scorer = scorer;
        this.storage = storage;
        this.submissions = submissions;
        this.quota = quota;
        this.mapper = mapper;
        this.clock = clock;
    }

    @Override
    public AiJobKind kind() {
        return AiJobKind.SPEAKING_GRADE;
    }

    @Override
    public Duration maxExternalTime() {
        return maxEngineTime;
    }

    @Override
    public Completion execute(AiJob job) throws AiCallException {
        JsonNode in = job.getInput();
        long submissionId = in.path("submissionId").asLong();
        double duration = in.path("durationSec").asDouble();
        Audio audio = new Audio(() -> storage.open(in.path("objectKey").asText()), in.path("sizeBytes").asLong());

        var strategy = strategies.stream().filter(s -> s.supports(in)).findFirst().orElseThrow();
        if (strategy.usesModel()) {
            var open = provider.unavailableFor(); // hỏi trước: job hoãn không được chạy lại engine dùng chung
            if (open.isPresent()) {
                throw new AiJobDeferred("AI provider circuit is open", open.get());
            }
        }

        Transcript transcript;
        List<String> spoken;
        Optional<String> unclear;
        EngineModels.Analysis analysis = null;
        try (var slot = engine.reserve()) {
            transcript = engine.transcribe(audio);
            spoken = SpeakingScorer.normalize(transcript.words());
            unclear = AiAutoRetry.isReflexSet(in) ? silentReason(spoken, duration)
                    : transcript.words().isEmpty() ? Optional.of("too_few_words") : scorer.unclearReason(transcript, duration, spoken);
            if (unclear.isEmpty()) {
                analysis = engine.analyze(audio, spoken);
                if (analysis.words().isEmpty()) { // engine báo không có tín hiệu: không chấm, hoàn lượt như bản ghi không rõ
                    unclear = Optional.of("low_confidence");
                }
            }
        } catch (SpeakingEngineException e) {
            throw engineFailure(e);
        }
        AiUsage engineUsage = new AiUsage("speaking-engine", "whisper", 0, 0, 0, 0, duration);
        if (unclear.isPresent() && autoRetry.applies(job)) {
            // D-147: lượt đã nộp thì chấm lại một lần trước khi hoàn lượt; finisher.fail đưa job về hàng đợi
            throw new AiCallException(false, "Unclear recording: " + unclear.get(), engineUsage, null);
        }
        if (unclear.isPresent()) {
            var result = SpeakingResult.unclear(unclear.get());
            // D-48: không chấm thì không trừ lượt, hoàn trong cùng transaction hoàn tất job
            return new Completion(result, engineUsage, j -> {
                attempts.lockAttempt(j.getAttemptId()); // lượt trước, quota sau
                if (autoRetry.applies(j)) {
                    // lượt vừa được nộp trong lúc chấm: đọc lại sau khi khóa; bỏ giao dịch này để job vào đường chấm lại
                    throw new IllegalStateException("Attempt submitted during grading, regrading the unclear recording");
                }
                finish(submissionId, result); // UNCLEAR không có band: câu tính 0 kèm lý do (D-147)
                if (j.isCharged()) { // bài giao (D-130) chưa trừ nên không có gì để hoàn
                    quota.refund(j);
                }
                scores.onSpeakingUnclear(submissionId, j.isCharged());
            });
        }

        var pron = scorer.pronunciation(analysis);
        var graded = strategy.grade(new SpeakingGradingStrategy.Ctx(in, transcript, pron, duration));
        var result = graded.result();
        return new Completion(result, graded.usage(), j -> {
            if (finish(submissionId, result)) { // kết quả đến trùng thì finish trả false, không cộng điểm lần hai
                scores.onSpeakingGraded(submissionId);
            }
        });
    }

    /** D-197 mục 3: câu phản xạ thường ngắn nên chỉ im lặng hoặc quá ngắn mới "không chấm" (không áp ngưỡng 3 giây, 5 từ của Nói thường). */
    private Optional<String> silentReason(List<String> spoken, double duration) {
        if (spoken.isEmpty()) {
            return Optional.of("too_few_words");
        }
        return duration < reflexProps.silentBelowSeconds() ? Optional.of("too_short") : Optional.empty();
    }

    private boolean finish(long submissionId, SpeakingResult result) {
        return submissions.finish(submissionId, result.status(), mapper.valueToTree(result), Instant.now(clock)) == 1;
    }

    private static AiCallException engineFailure(SpeakingEngineException e) {
        return e.deferFor() != null ? new AiJobDeferred(e.getMessage(), e.deferFor())
                : new AiCallException(e.isRetryable(), e.getMessage(), null, e);
    }
}
