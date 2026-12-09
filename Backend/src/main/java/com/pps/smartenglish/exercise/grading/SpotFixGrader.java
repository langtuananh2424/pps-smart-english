package com.pps.smartenglish.exercise.grading;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.exercise.domain.QuestionType;
import org.springframework.stereotype.Component;

/** key {position,corrections:[...]}, answer {position,correction}. */
@Component
class SpotFixGrader implements QuestionGrader {

    @Override
    public QuestionType type() {
        return QuestionType.GRAMMAR_SPOT_FIX;
    }

    @Override
    public boolean isCorrect(GradingInput input, JsonNode answer) {
        Long position = JsonValues.integer(input.answerKey().path("position"));
        return position != null && position.equals(JsonValues.integer(answer.path("position")))
                && TextMatch.matches(answer.path("correction"), input.answerKey().path("corrections"));
    }
}
