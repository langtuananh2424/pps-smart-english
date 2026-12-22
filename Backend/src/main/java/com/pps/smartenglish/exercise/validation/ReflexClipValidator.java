package com.pps.smartenglish.exercise.validation;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.ai.config.ReflexClipProperties;
import com.pps.smartenglish.exercise.domain.QuestionType;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * Câu của Clip phản xạ (D-248): payload {prompt (≤ 300 ký tự), at (giây video dừng, ≥ 0, lẻ tới 0,1 giây), sampleAnswer? (≤ 500),
 * hint? (≤ 300), maxSeconds? (theo cấu hình)}; không có answerKey. Nhóm có video và mốc không trùng do GroupLayoutCheck kiểm.
 */
@Component
class ReflexClipValidator implements QuestionValidator {

    static final int MAX_PROMPT = 300;
    static final int MAX_SAMPLE = 500;
    static final int MAX_HINT = 300;
    static final double MAX_AT = 6 * 60 * 60; // video dài hơn 6 giờ coi như nhập nhầm

    private final ReflexClipProperties props;

    ReflexClipValidator(ReflexClipProperties props) {
        this.props = props;
    }

    @Override
    public QuestionType type() {
        return QuestionType.REFLEX_CLIP;
    }

    @Override
    public void validate(QuestionDraft d, Set<String> grammarCodes) {
        JsonNode payload = JsonRules.object(d.payload(), "payload", Set.of("prompt", "at", "sampleAnswer", "hint", "maxSeconds"));
        JsonRules.text(payload, "prompt", "payload", MAX_PROMPT);
        JsonNode at = payload.get("at");
        if (at == null || !at.isNumber() || at.asDouble() < 0 || at.asDouble() > MAX_AT) {
            throw JsonRules.bad("payload.at", "Bắt buộc, là số giây không âm");
        }
        if (Math.abs(at.asDouble() * 10 - Math.rint(at.asDouble() * 10)) > 1e-6) {
            throw JsonRules.bad("payload.at", "Mốc dừng lẻ tối đa tới 0,1 giây");
        }
        if (payload.has("sampleAnswer")) {
            JsonRules.text(payload, "sampleAnswer", "payload", MAX_SAMPLE);
        }
        if (payload.has("hint")) {
            JsonRules.text(payload, "hint", "payload", MAX_HINT);
        }
        if (payload.has("maxSeconds")) {
            int seconds = JsonRules.integer(payload, "maxSeconds", "payload");
            if (seconds < props.minSeconds() || seconds > props.maxSeconds()) {
                throw JsonRules.bad("payload.maxSeconds", "Từ " + props.minSeconds() + " đến " + props.maxSeconds() + " giây");
            }
        }
        JsonRules.requireNone(d.answerKey(), "answerKey", "Câu Clip phản xạ không có answerKey");
    }
}
