package com.pps.smartenglish.exercise.validation;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.exercise.domain.QuestionType;
import com.pps.smartenglish.exercise.domain.SpeakingVariant;
import java.util.HashSet;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * Câu nói (FR-AI-03, D-202); không có answerKey. Không biến thể: payload {part 1|2|3, prompt (tối đa 2000 ký tự), cueCard? (chỉ part 2),
 * maxSeconds? 10..180}, thiếu maxSeconds thì mặc định theo part ở SpeakingQuestionProvider (D-43).
 * AFTER_AUDIO (D-154 mục 4): {prompt, maxSeconds?}, audio mẫu nằm ở nhóm (GroupLayoutCheck bắt buộc).
 * VIDEO_* (D-154 mục 5, D-158): {at (giây, >= 0), prompt, maxSeconds?} + cue (VIDEO_CUE) hoặc instruction (VIDEO_DISCUSS); ảnh VIDEO_PICTURE là
 * media của câu. at tăng dần theo thứ tự câu và nhỏ hơn thời lượng video: kiểm chéo ở GroupLayoutCheck vì cần nhóm.
 */
@Component
class SpeakingValidator implements QuestionValidator {

    static final int MAX_PROMPT = 2000;
    static final int MIN_SECONDS = 10;
    static final int MAX_SECONDS = 180;

    @Override
    public QuestionType type() {
        return QuestionType.SPEAKING;
    }

    @Override
    public void validate(QuestionDraft d, Set<String> grammarCodes) {
        SpeakingVariant variant = SpeakingVariant.fromCode(d.variant());
        if (d.variant() != null && variant == null) {
            throw JsonRules.bad("variant", "Biến thể không hợp lệ cho dạng Luyện nói");
        }
        if (variant == null) {
            free(d);
        } else {
            recorded(d, variant);
        }
    }

    private static void free(QuestionDraft d) {
        JsonNode payload = JsonRules.object(d.payload(), "payload", Set.of("part", "prompt", "cueCard", "maxSeconds"));
        int part = JsonRules.integer(payload, "part", "payload");
        if (part < 1 || part > 3) {
            throw JsonRules.bad("payload.part", "Chỉ nhận 1, 2 hoặc 3");
        }
        prompt(payload);
        if (payload.has("cueCard")) {
            if (part != 2) {
                throw JsonRules.bad("payload.cueCard", "Chỉ dùng cho part 2");
            }
            JsonRules.texts(JsonRules.array(payload, "cueCard", "payload", 1), "payload.cueCard", false);
        }
        seconds(payload);
        JsonRules.requireNone(d.answerKey(), "answerKey", "Câu nói không có answerKey");
    }

    /** AFTER_AUDIO và VIDEO_*: không có part; VIDEO_* thêm mốc at và trường riêng của biến thể. */
    private static void recorded(QuestionDraft d, SpeakingVariant variant) {
        Set<String> allowed = new HashSet<>(Set.of("prompt", "maxSeconds"));
        if (variant.video()) {
            allowed.add("at");
        }
        if (variant.extraField() != null) {
            allowed.add(variant.extraField());
        }
        JsonNode payload = JsonRules.object(d.payload(), "payload", allowed);
        if (variant.video() && JsonRules.integer(payload, "at", "payload") < 0) {
            throw JsonRules.bad("payload.at", "Mốc dừng phải từ 0 giây");
        }
        prompt(payload);
        String extra = variant.extraField();
        if (extra != null && JsonRules.text(payload, extra, "payload").length() > MAX_PROMPT) {
            throw JsonRules.bad("payload." + extra, "Tối đa " + MAX_PROMPT + " ký tự");
        }
        seconds(payload);
        JsonRules.requireNone(d.answerKey(), "answerKey", variant.video() ? "Câu video phản xạ không có answerKey" : "Câu nộp bản ghi không có answerKey");
    }

    private static void prompt(JsonNode payload) {
        if (JsonRules.text(payload, "prompt", "payload").length() > MAX_PROMPT) {
            throw JsonRules.bad("payload.prompt", "Tối đa " + MAX_PROMPT + " ký tự");
        }
    }

    private static void seconds(JsonNode payload) {
        if (payload.has("maxSeconds")) {
            int seconds = JsonRules.integer(payload, "maxSeconds", "payload");
            if (seconds < MIN_SECONDS || seconds > MAX_SECONDS) {
                throw JsonRules.bad("payload.maxSeconds", "Từ " + MIN_SECONDS + " đến " + MAX_SECONDS + " giây");
            }
        }
    }
}
