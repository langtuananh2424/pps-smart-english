package com.pps.smartenglish.exercise.grading;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.exercise.domain.QuestionType;
import org.springframework.stereotype.Component;

/** key {blanks:{id:[đáp án chấp nhận]}}, answer {blanks:{id:giá trị}}. */
@Component
class ClozeGrader implements QuestionGrader {

    @Override
    public QuestionType type() {
        return QuestionType.CONNECTIVE_CLOZE;
    }

    @Override
    public boolean isCorrect(GradingInput input, JsonNode answer) {
        JsonNode expected = input.answerKey().path("blanks");
        JsonNode given = answer.path("blanks");
        if (!expected.isObject() || !given.isObject() || expected.isEmpty()) {
            return false;
        }
        for (var e : expected.properties()) {
            if (!TextMatch.matches(given.get(e.getKey()), e.getValue())) {
                return false;
            }
        }
        return true;
    }
}
