package com.pps.smartenglish.exercise.grading;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.exercise.domain.QuestionType;

/** Cơ sở cho các dạng điền chữ: key {accepted:[...]}, answer {text}; maxWords tùy chọn. */
abstract class TextAnswerGrader implements QuestionGrader {

    private final QuestionType type;
    private final boolean dropPunct;

    TextAnswerGrader(QuestionType type, boolean dropPunct) {
        this.type = type;
        this.dropPunct = dropPunct;
    }

    @Override
    public QuestionType type() {
        return type;
    }

    @Override
    public boolean isCorrect(GradingInput input, JsonNode answer) {
        Long maxWords = input.payload() == null ? null : JsonValues.integer(input.payload().path("maxWords"));
        JsonNode accepted = input.answerKey() == null ? null : input.answerKey().path("accepted");
        return TextMatch.matches(answer.path("text"), accepted, dropPunct, maxWords);
    }
}
