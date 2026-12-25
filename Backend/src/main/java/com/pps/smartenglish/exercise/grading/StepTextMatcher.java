package com.pps.smartenglish.exercise.grading;

import com.pps.smartenglish.catalog.api.AnswerTextMatcher;
import org.springframework.stereotype.Component;

@Component
class StepTextMatcher implements AnswerTextMatcher {

    @Override
    public boolean matches(String given, Iterable<String> accepted) {
        String normalized = TextMatch.normalize(given, false);
        for (String answer : accepted) {
            if (!normalized.isEmpty() && normalized.equals(TextMatch.normalize(answer, false))) {
                return true;
            }
        }
        return false;
    }
}
