package com.pps.smartenglish.ai.speaking;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.ai.config.SpeakingReflexProperties;
import com.pps.smartenglish.ai.provider.AiCallException;
import com.pps.smartenglish.ai.provider.AiUsage;
import com.pps.smartenglish.ai.speaking.SpeakingQuestionSource.SpeakingQuestion;
import java.util.List;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * D-198 mục 1: câu của bộ phản xạ nói chấm nền chỉ bằng engine (phát âm, trôi chảy, transcript), không gọi Cam và không trừ lượt.
 * Chưa có overall: điểm câu còn chờ "đúng ý" của job chấm bộ (ReflexSetResults).
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
class ReflexSetSpeakingStrategy implements SpeakingGradingStrategy {

    private final SpeakingScorer scorer;
    private final SpeakingReflexProperties props;

    ReflexSetSpeakingStrategy(SpeakingScorer scorer, SpeakingReflexProperties props) {
        this.scorer = scorer;
        this.props = props;
    }

    @Override
    public boolean supports(JsonNode input) {
        return SpeakingQuestion.isBatchGraded(input.path("reflexType").asText()); // D-248: câu bước nói của Clip phản xạ chấm như nhau
    }

    @Override
    public boolean usesModel() {
        return false;
    }

    @Override
    public Graded grade(Ctx c) throws AiCallException {
        var words = c.transcript().words();
        Integer ms = c.in().path("reflexMs").isInt() ? c.in().path("reflexMs").asInt() : null;
        var reflex = new SpeakingResult.Reflex(ms, props.speedOf(ms), props.fastBelowMs(), props.slowAboveMs(), null, null);
        var result = new SpeakingResult(SpeakingSubmission.GRADED, null, c.transcript().text(), null, null, scorer.fluency(words),
                c.pron().meanScore(), c.pron().wrongWords(), null, List.of(), null, null, reflex);
        return new Graded(result, new AiUsage("speaking-engine", "whisper", 0, 0, 0, 0, c.durationSec()));
    }
}
