package com.pps.smartenglish.ai.speaking;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.ai.dto.SpeakingGrade;
import com.pps.smartenglish.ai.provider.AiCall;
import com.pps.smartenglish.ai.provider.AiCallException;
import com.pps.smartenglish.ai.provider.AiGradingProvider;
import com.pps.smartenglish.ai.provider.AiResult;
import com.pps.smartenglish.ai.service.Prompts;
import com.pps.smartenglish.ai.speaking.EngineModels.Transcript;
import com.pps.smartenglish.ai.speaking.SpeakingScorer.Fluency;
import java.util.List;
import java.util.Locale;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/** FR-AI-03 / D-48: code tính phát âm và trôi chảy, Haiku chấm từ vựng và ngữ pháp, band tổng. Mặc định cho mọi câu Nói thường. */
@Component
@Order(Ordered.LOWEST_PRECEDENCE)
class IeltsSpeakingStrategy implements SpeakingGradingStrategy {

    private static final int LLM_MAX_TOKENS = 1500;
    private static final int MAX_SUGGESTIONS = 5;

    private final AiGradingProvider provider;
    private final Prompts prompts;
    private final SpeakingScorer scorer;

    IeltsSpeakingStrategy(AiGradingProvider provider, Prompts prompts, SpeakingScorer scorer) {
        this.provider = provider;
        this.prompts = prompts;
        this.scorer = scorer;
    }

    @Override
    public boolean supports(JsonNode input) {
        return true;
    }

    @Override
    public Graded grade(Ctx c) throws AiCallException {
        Transcript transcript = c.transcript();
        Fluency fluency = scorer.fluency(transcript.words());
        var llm = grade(c.in(), transcript, fluency);
        var grade = llm.data();
        double lexical = SpeakingScorer.clampBand(grade.lexicalBand());
        double grammar = SpeakingScorer.clampBand(grade.grammarBand());
        double overall = SpeakingScorer.overall(c.pron().band(), fluency.band(), lexical, grammar);
        var suggestions = grade.suggestions() == null ? List.<SpeakingGrade.Suggestion>of()
                : grade.suggestions().stream().limit(MAX_SUGGESTIONS).toList();
        var result = new SpeakingResult(SpeakingSubmission.GRADED, null, transcript.text(),
                new SpeakingResult.Bands(c.pron().band(), fluency.band(), lexical, grammar), overall, fluency, c.pron().meanScore(),
                c.pron().wrongWords(), grade.feedback(), suggestions);
        return new Graded(result, llm.usage().withAudio(c.durationSec()));
    }

    private AiResult<SpeakingGrade> grade(JsonNode in, Transcript t, Fluency f) throws AiCallException {
        StringBuilder cue = new StringBuilder();
        in.path("cueCard").forEach(c -> cue.append("- ").append(c.asText()).append('\n'));
        String user = "Part: " + in.path("part").asInt() + "\n"
                + "Đề: " + in.path("prompt").asText() + "\n"
                + (cue.length() > 0 ? "Gợi ý của đề (cue card):\n" + cue : "")
                + String.format(Locale.ROOT, "Chỉ số trôi chảy (tham khảo): %.0f từ/phút, %d khoảng lặng trên 1 giây, nói %.0f%% thời gian\n",
                        f.wordsPerMinute(), f.longPauses(), f.speechRatio() * 100)
                + "Bản chép lời:\n===\n" + t.text() + "\n===\n";
        return provider.complete(new AiCall<>(prompts.speakingRubric(), user, SpeakingGrade.class, LLM_MAX_TOKENS));
    }
}
