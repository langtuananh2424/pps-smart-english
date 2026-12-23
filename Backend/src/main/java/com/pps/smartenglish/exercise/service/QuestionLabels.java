package com.pps.smartenglish.exercise.service;

import com.pps.smartenglish.exercise.domain.QuestionType;
import com.pps.smartenglish.exercise.domain.SpeakingVariant;
import com.pps.smartenglish.shared.error.Msg;
import java.util.Locale;

/** Tên dạng câu trong câu lỗi, dịch theo ngôn ngữ; bản tiếng Việt khớp QuestionType.label (D-193). */
final class QuestionLabels {

    private QuestionLabels() {}

    static Msg of(QuestionType type) {
        return of(type, null);
    }

    static Msg of(QuestionType type, String variant) {
        SpeakingVariant v = type == QuestionType.SPEAKING ? SpeakingVariant.fromCode(variant) : null;
        String key = "question_label_" + (v == null ? type.name() : v.name()).toLowerCase(Locale.ROOT);
        return Msg.of(key);
    }
}
