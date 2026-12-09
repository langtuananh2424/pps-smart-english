package com.pps.smartenglish.exercise.validation;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.ai.config.SpeakingReflexProperties;
import com.pps.smartenglish.exercise.domain.QuestionType;
import com.pps.smartenglish.exercise.listening.AudioMediaService;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * Câu của bộ phản xạ nói (D-183, D-197): payload {prompt (≤ 300 ký tự), audioAssetId? (audio READY), maxSeconds? (15..30 theo cấu hình)};
 * không có answerKey. Thiếu audio thì trình duyệt đọc prompt bằng giọng của thiết bị; thiếu maxSeconds thì mặc định theo cấu hình.
 */
@Component
class SpeakingReflexValidator implements QuestionValidator {

    static final int MAX_PROMPT = 300;

    private final AudioMediaService audio;
    private final SpeakingReflexProperties props;

    SpeakingReflexValidator(AudioMediaService audio, SpeakingReflexProperties props) {
        this.audio = audio;
        this.props = props;
    }

    @Override
    public QuestionType type() {
        return QuestionType.SPEAKING_REFLEX;
    }

    @Override
    public void validate(QuestionDraft d, Set<String> grammarCodes) {
        JsonNode payload = JsonRules.object(d.payload(), "payload", Set.of("prompt", "audioAssetId", "maxSeconds"));
        JsonRules.text(payload, "prompt", "payload", MAX_PROMPT);
        if (payload.has("audioAssetId")) {
            int id = JsonRules.integer(payload, "audioAssetId", "payload");
            if (id < 1) {
                throw JsonRules.bad("payload.audioAssetId", "Không hợp lệ");
            }
            audio.requireAudio(id); // chưa tải xong hoặc không phải audio thì 400
        }
        if (payload.has("maxSeconds")) {
            int seconds = JsonRules.integer(payload, "maxSeconds", "payload");
            if (seconds < props.minSeconds() || seconds > props.maxSeconds()) {
                throw JsonRules.bad("payload.maxSeconds", "Từ " + props.minSeconds() + " đến " + props.maxSeconds() + " giây");
            }
        }
        JsonRules.requireNone(d.answerKey(), "answerKey", "Câu phản xạ nói không có answerKey");
    }
}
