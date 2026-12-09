package com.pps.smartenglish.exercise.grading;

import com.pps.smartenglish.exercise.domain.QuestionType;
import org.springframework.stereotype.Component;

@Component
class FillTextGrader extends TextAnswerGrader {

    FillTextGrader() {
        super(QuestionType.FILL_TEXT, false);
    }
}
