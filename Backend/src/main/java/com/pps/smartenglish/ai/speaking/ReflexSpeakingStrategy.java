package com.pps.smartenglish.ai.speaking;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.ai.dto.ReflexSpeakingGrade;
import com.pps.smartenglish.ai.provider.AiCall;
import com.pps.smartenglish.ai.provider.AiCallException;
import com.pps.smartenglish.ai.provider.AiGradingProvider;
import com.pps.smartenglish.ai.reflex.ReflexScoring;
import com.pps.smartenglish.ai.reflex.ReflexScoring.Evidence;
import com.pps.smartenglish.ai.service.Prompts;
import java.util.List;
import java.util.Locale;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * D-177: câu Video phản xạ chấm theo rubric v3 kiểu Cambridge của pps-education. GV và DM do Haiku chấm theo checkpoint, P là điểm
 * phát âm của engine quy ra %, cổng C3, C4 và trần do code áp. Điểm câu = trung bình ba tiêu chí.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
class ReflexSpeakingStrategy implements SpeakingGradingStrategy {

    private static final int LLM_MAX_TOKENS = 1200;

    private final AiGradingProvider provider;
    private final Prompts prompts;
    private final SpeakingProperties props;

    ReflexSpeakingStrategy(AiGradingProvider provider, Prompts prompts, SpeakingProperties props) {
        this.provider = provider;
        this.prompts = prompts;
        this.props = props;
    }

    @Override
    public boolean supports(JsonNode input) {
        return input.hasNonNull("reflexType") && !SpeakingQuestionSource.SpeakingQuestion.REFLEX_SET.equals(input.path("reflexType").asText());
    }

    @Override
    public Graded grade(Ctx c) throws AiCallException {
        var in = c.in();
        var words = c.transcript().words();
        double pause = ReflexScoring.longestPause(words.stream().map(w -> new double[] {w.start(), w.end()}).toList());
        var spoken = SpeakingScorer.normalize(words);
        var evidence = new Evidence(spoken.size(), pause, "VIDEO_PICTURE".equals(in.path("reflexType").asText()));
        var cue = new StringBuilder();
        in.path("cueCard").forEach(x -> cue.append(cue.length() > 0 ? "; " : "").append(x.asText()));
        String user = "Dạng đề: " + in.path("reflexType").asText() + "\n"
                + "Đề: " + in.path("prompt").asText() + "\n"
                + (cue.length() == 0 ? "" : "Gợi ý của đề: " + cue + "\n")
                + String.format(Locale.ROOT, "Số từ tiếng Anh nhận ra: %d; thời gian nói tối đa %d giây; khoảng lặng dài nhất giữa các từ: %.1f giây\n",
                        evidence.words(), in.path("maxSeconds").asInt(), pause)
                + "Bản chép lời bài nói:\n===\n" + c.transcript().text() + "\n===\n";
        var llm = provider.complete(new AiCall<>(prompts.reflexSpeakingRubric(), user, ReflexSpeakingGrade.class, LLM_MAX_TOKENS));
        var g = llm.data();
        ReflexScoring.Scores s;
        try {
            s = ReflexScoring.speaking(g.gv(), g.dm(), g.gates(), g.redGrammarErrors(), (int) Math.round(c.pron().meanScore() * 100), evidence);
        } catch (IllegalArgumentException e) {
            throw new AiCallException(true, "Kết quả chấm Video phản xạ không hợp lệ: " + e.getMessage(), llm.usage(), e);
        }
        var criteria = List.of(criterion(ReflexScoring.GV, s.gv()), criterion(ReflexScoring.DM, s.dm()), criterion(ReflexScoring.P, s.p()));
        double overall = s.total() * props.bandMax() / 100; // credit = overall / bandMax = scorePercent / 100
        var result = new SpeakingResult(SpeakingSubmission.GRADED, null, c.transcript().text(), null, overall, null, c.pron().meanScore(),
                c.pron().wrongWords(), g.feedback(), List.of(), s.total(), criteria);
        return new Graded(result, llm.usage().withAudio(c.durationSec()));
    }

    private static SpeakingResult.Criterion criterion(String code, int percent) {
        return new SpeakingResult.Criterion(code, ReflexScoring.NAMES.get(code), percent);
    }
}
