package com.pps.smartenglish.exercise.service;

import static com.pps.smartenglish.exercise.service.RewriteRules.Verdict.CORRECT;
import static com.pps.smartenglish.exercise.service.RewriteRules.Verdict.NEEDS_AI;
import static com.pps.smartenglish.exercise.service.RewriteRules.Verdict.WRONG;
import static org.junit.jupiter.api.Assertions.assertEquals;

import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.pps.smartenglish.exercise.domain.Question;
import com.pps.smartenglish.exercise.domain.QuestionType;
import org.junit.jupiter.api.Test;

class RewriteRulesTest {

    private static final JsonNodeFactory JSON = JsonNodeFactory.instance;

    private final RewriteRules rules = new RewriteRules();

    private static Question rewriteQuestion(String... accepted) {
        var payload = JSON.objectNode().put("requiredWord", "because");
        var key = JSON.objectNode();
        var answers = key.putArray("acceptedAnswers");
        for (String sample : accepted) {
            answers.add(sample);
        }
        return new Question(1L, QuestionType.CONNECTIVE_REWRITE, "Rewrite the sentence.", payload, key, null, 1);
    }

    private RewriteRules.Result check(Question question, String answer) {
        return rules.check(question, JSON.objectNode().put("text", answer));
    }

    @Test
    void matchesNormalizedAlternativesAndReturnsTheOriginalSample() {
        String sample = "I’m home because it’s late .";
        var question = rewriteQuestion("I am home because it is late.", sample);
        var result = check(question, "\u00a0I'M\u202f   HOME BECAUSE IT'S LATE ! ;\t");
        assertEquals(CORRECT, result.verdict());
        assertEquals(sample, result.corrected());
    }

    @Test
    void onlyRemovesTheSpecifiedTrailingPunctuation() {
        var question = rewriteQuestion("I left because it rained.");
        assertEquals(NEEDS_AI, check(question, "I left, because it rained.").verdict());
        assertEquals(NEEDS_AI, check(question, "I left because it rained-").verdict());
    }

    @Test
    void rejectsEmptyAfterNormalizationEvenWithoutSampleAnswers() {
        var question = rewriteQuestion(". !");
        assertEquals(WRONG, check(question, "\u00a0 . ; ?  : ").verdict());
        question.setAnswerKey(null);
        assertEquals(WRONG, check(question, "\u00a0 . ; ?  : ").verdict());
    }

    @Test
    void requiresTheWholeWordEvenWhenTheAnswerMatchesASample() {
        var question = rewriteQuestion("I wrote becausex.", "I wrote because.");
        assertEquals(WRONG, check(question, "I wrote BECAUSEX.").verdict());
        assertEquals(CORRECT, check(question, "I wrote BECAUSE.").verdict());
    }

    @Test
    void enforcesTheRewriteCharacterLimitBeforeComparing() {
        var question = rewriteQuestion("because");
        assertEquals(CORRECT, check(question, "because" + ".".repeat(993)).verdict());
        assertEquals(WRONG, check(question, "because" + ".".repeat(994)).verdict());
    }
}
