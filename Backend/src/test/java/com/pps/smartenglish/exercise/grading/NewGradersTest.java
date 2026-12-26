package com.pps.smartenglish.exercise.grading;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** FR-EX-04/05: các kiểu chấm mới, thuần trong bộ nhớ. */
class NewGradersTest {

    private static final ObjectMapper JSON = new ObjectMapper();

    private static JsonNode j(String s) {
        try {
            return JSON.readTree(s);
        } catch (Exception e) {
            throw new IllegalArgumentException(e);
        }
    }

    private static GradingInput in(String payload, String key) {
        return new GradingInput(key == null ? null : j(key), Set.of(), payload == null ? null : j(payload));
    }

    private static void assertCredit(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual), "expected " + expected + " but was " + actual);
    }

    // ---- CHOICE_ONE ----

    @Test
    void choiceOneGradesSingleChoice() {
        var grader = new McqGrader();
        var input = choices(null, 7L);
        assertEquals(com.pps.smartenglish.exercise.domain.QuestionType.CHOICE_ONE, grader.type());
        assertTrue(grader.isCorrect(input, j("{\"choiceId\":7}")));
        assertFalse(grader.isCorrect(input, j("{\"choiceId\":8}")));
        assertFalse(grader.isCorrect(input, j("{\"choiceId\":18446744073709551623}")));
        assertEquals(7, grader.correctAnswer(input).get("choiceId").asInt());
    }

    // ---- CHOICE_MANY ----

    private final MultiChoiceGrader multi = new MultiChoiceGrader();

    private static GradingInput choices(String payload, Long... correct) {
        return new GradingInput(null, Set.of(correct), payload == null ? null : j(payload));
    }

    @Test
    void multiChoicePartialUsesD44Formula() {
        var input = choices(null, 1L, 2L, 3L);
        assertTrue(multi.isCorrect(input, j("{\"choiceIds\":[3,1,2]}")));
        assertCredit("1", multi.credit(input, j("{\"choiceIds\":[1,2,3]}")));
        assertCredit("0.6667", multi.credit(input, j("{\"choiceIds\":[1,2]}"))); // thiếu một
        assertCredit("0.5000", multi.credit(input, j("{\"choiceIds\":[1,2,3,9,8,7]}"))); // thừa: 3 ÷ 6
        assertCredit("0.3333", multi.credit(input, j("{\"choiceIds\":[1,9]}")));
        assertCredit("0", multi.credit(input, j("{\"choiceIds\":[9]}")));
        assertCredit("0.3333", multi.credit(input, j("{\"choiceIds\":[1,1,1]}"))); // trùng chỉ tính một lần
        assertFalse(multi.isCorrect(input, j("{\"choiceIds\":[1,2]}")));
    }

    @Test
    void multiChoiceAllMode() {
        var input = choices("{\"scoring\":\"ALL\"}", 1L, 2L);
        assertCredit("1", multi.credit(input, j("{\"choiceIds\":[2,1]}")));
        assertCredit("0", multi.credit(input, j("{\"choiceIds\":[1]}")));
        assertCredit("0", multi.credit(input, j("{\"choiceIds\":[1,2,3]}")));
    }

    @Test
    void multiChoiceWithoutScoringDefaultsToPartial() {
        var answer = j("{\"choiceIds\":[1]}");
        assertCredit("0.5", multi.credit(choices(null, 1L, 2L), answer));
        assertCredit("0.5", multi.credit(choices("{}", 1L, 2L), answer));
    }

    @Test
    void identifyCountsUniqueSpansAndUsesTheLargerSide() {
        var identify = new PickInTextGrader();
        String first = "{\"start\":0,\"end\":1,\"element\":\"PASSIVE\"}";
        String second = "{\"start\":2,\"end\":3,\"element\":\"INVERSION\"}";
        String extra = "{\"start\":3,\"end\":4,\"element\":\"PASSIVE\"}";
        var input = in(null, "{\"spans\":[" + first + "," + second + "]}");
        assertCredit("0.5", identify.credit(input, j("{\"spans\":[" + first + "," + first + "]}")));
        assertCredit("0.6667", identify.credit(input, j("{\"spans\":[" + first + "," + second + "," + extra + "]}")));
        assertCredit("0", identify.credit(input, j("{\"spans\":[{}]}")));
    }

    @Test
    void multiChoiceEmptyOrMalformedIsZero() {
        var input = choices(null, 1L, 2L);
        for (String bad : new String[] {"{}", "{\"choiceIds\":[]}", "{\"choiceIds\":\"1\"}", "{\"choiceIds\":[\"x\"]}",
                "{\"choiceIds\":[1.5]}", "{\"choiceIds\":null}", "[]"}) {
            assertFalse(multi.isCorrect(input, j(bad)), bad);
            assertCredit("0", multi.credit(input, j(bad)));
        }
        assertFalse(multi.isCorrect(choices(null), j("{\"choiceIds\":[]}"))); // câu không có đáp án đúng
        assertEquals("{\"choiceIds\":[1,2]}", multi.correctAnswer(input).toString());
    }

    // ---- TRUE_FALSE ----

    private final TrueFalseGrader tf = new TrueFalseGrader();

    @Test
    void trueFalseGradingUsesVariantAndRejectsMissingOrUnknownVariants() {
        var yes = j("{\"value\":\"YES\"}");
        assertTrue(tf.isCorrect(new GradingInput(yes, Set.of(), null, "YNNG"), j("{\"value\":\"yes\"}")));
        assertFalse(tf.isCorrect(new GradingInput(yes, Set.of(), null, "TFNG"), yes));
        assertFalse(tf.isCorrect(new GradingInput(yes, Set.of(), null, "UNKNOWN"), yes));
        assertFalse(tf.isCorrect(new GradingInput(yes, Set.of()), yes));
    }

    @Test
    void trueFalse() {
        var input = new GradingInput(j("{\"value\":\"NOT_GIVEN\"}"), Set.of(), null, "TFNG");
        assertTrue(tf.isCorrect(input, j("{\"value\":\"NOT_GIVEN\"}")));
        assertTrue(tf.isCorrect(input, j("{\"value\":\" not_given \"}")));
        assertFalse(tf.isCorrect(input, j("{\"value\":\"TRUE\"}")));
        assertFalse(tf.isCorrect(input, j("{\"value\":\"YES\"}"))); // ngoài tập lựa chọn
        assertFalse(tf.isCorrect(input, j("{}")));
        assertFalse(tf.isCorrect(input, j("{\"value\":true}")));
        assertFalse(tf.isCorrect(input, j("{\"value\":null}")));
        assertFalse(tf.isCorrect(in(null, "{\"answer\":\"TRUE\"}"), j("{\"value\":\"TRUE\"}")));
    }

    @Test
    void spotFixNormalizesTheCorrectionButStillChecksPosition() {
        var spotFix = new FixErrorGrader();
        var input = in(null, "{\"position\":2,\"corrections\":[\"IT’S READY!\"]}");
        assertTrue(spotFix.isCorrect(input, j("{\"position\":2,\"correction\":\" it's\u202f ready. \"}")));
        assertFalse(spotFix.isCorrect(input, j("{\"position\":1,\"correction\":\"it's ready\"}")));
        assertFalse(spotFix.isCorrect(input, j("{\"position\":2,\"correction\":\"its ready\"}")));
        assertFalse(spotFix.isCorrect(in(null, "{\"position\":2,\"corrections\":[\".\"]}"), j("{\"position\":2,\"correction\":\"?\"}")));
    }

    @Test
    void spotFixPunctuationOnlyCorrectionIsGradedExactly() {
        var spotFix = new FixErrorGrader();
        var input = in(null, "{\"position\":1,\"corrections\":[\";\"]}");
        assertTrue(spotFix.isCorrect(input, j("{\"position\":1,\"correction\":\" ; \"}")));
        assertFalse(spotFix.isCorrect(input, j("{\"position\":1,\"correction\":\",\"}")));
    }

    @Test
    void connectiveMatchAndVideoStillRequireFullCredit() {
        var match = new MatchGrader();
        var pairs = in("{\"scoring\":\"ALL\"}", "{\"matches\":{\"1\":\"a\",\"2\":\"b\"}}");
        assertCredit("1", match.credit(pairs, j("{\"matches\":{\"1\":\"a\",\"2\":\"b\"}}")));
        assertCredit("0", match.credit(pairs, j("{\"matches\":{\"1\":\"a\"}}")));
        assertCredit("0", match.credit(pairs, j("{\"matches\":{\"1\":\"A\",\"2\":\"b\"}}")));
        var video = new MultiChoiceGrader();
        var choices = choices("{\"scoring\":\"ALL\"}", 1L, 2L);
        assertCredit("1", video.credit(choices, j("{\"choiceIds\":[1,2]}")));
        assertCredit("0", video.credit(choices, j("{\"choiceIds\":[1]}")));
    }

    // ---- MATCH Cách A ----

    private final MatchGrader match = new MatchGrader();

    @Test
    void matchOptionsAllowsRepeatedOptions() {
        var input = in(null, "{\"matches\":{\"q1\":\"A\",\"q2\":\"A\",\"q3\":\"C\"}}");
        assertTrue(match.isCorrect(input, j("{\"matches\":{\"q3\":\"C\",\"q2\":\"A\",\"q1\":\"A\"}}")));
        assertFalse(match.isCorrect(input, j("{\"matches\":{\"q1\":\"A\",\"q2\":\"B\",\"q3\":\"C\"}}")));
        assertFalse(match.isCorrect(input, j("{\"matches\":{\"q1\":\"A\",\"q2\":\"A\"}}")));
        assertFalse(match.isCorrect(input, j("{\"matches\":{\"q1\":\"A\",\"q2\":\"A\",\"q3\":\"C\",\"q4\":\"D\"}}")));
        assertFalse(match.isCorrect(input, j("{\"matches\":{\"q1\":[\"A\"],\"q2\":\"A\",\"q3\":\"C\"}}")));
        assertFalse(match.isCorrect(input, j("{\"matches\":\"x\"}")));
        assertFalse(match.isCorrect(input, j("{}")));
    }

    // ---- D-140: MATCH Cách A chấm từng phần (mặc định) hoặc ALL ----

    @Test
    void matchOptionsPartialIsDefaultAndExtraKeysNeverRaiseCredit() {
        var input = in(null, "{\"matches\":{\"q1\":\"A\",\"q2\":\"A\",\"q3\":\"C\",\"q4\":\"D\"}}");
        assertCredit("1", match.credit(input, j("{\"matches\":{\"q1\":\"A\",\"q2\":\"A\",\"q3\":\"C\",\"q4\":\"D\"}}")));
        assertCredit("0.75", match.credit(input, j("{\"matches\":{\"q1\":\"A\",\"q2\":\"B\",\"q3\":\"C\",\"q4\":\"D\"}}")));
        assertCredit("0.5", match.credit(input, j("{\"matches\":{\"q1\":\"A\",\"q2\":\"A\"}}")));
        assertCredit("0.8", match.credit(input, j("{\"matches\":{\"q1\":\"A\",\"q2\":\"A\",\"q3\":\"C\",\"q4\":\"D\",\"q5\":\"E\"}}"))); // 4 ÷ 5
        assertCredit("0", match.credit(input, j("{\"matches\":\"x\"}")));
    }

    @Test
    void matchOptionsAllModeIsAllOrNothing() {
        var input = in("{\"scoring\":\"ALL\"}", "{\"matches\":{\"q1\":\"A\",\"q2\":\"B\"}}");
        assertCredit("1", match.credit(input, j("{\"matches\":{\"q1\":\"A\",\"q2\":\"B\"}}")));
        assertCredit("0", match.credit(input, j("{\"matches\":{\"q1\":\"A\",\"q2\":\"A\"}}")));
    }

    @Test
    void registryRoutesEveryNewTypeAndSwallowsGraderErrors() {
        var registry = new GraderRegistry(java.util.List.of(multi, tf, new GapFillGrader(), match));
        for (var t : java.util.List.of(com.pps.smartenglish.exercise.domain.QuestionType.CHOICE_MANY,
                com.pps.smartenglish.exercise.domain.QuestionType.TRUE_FALSE, com.pps.smartenglish.exercise.domain.QuestionType.GAP_FILL,
                com.pps.smartenglish.exercise.domain.QuestionType.MATCH)) {
            assertTrue(registry.isAutoGraded(t), t.name());
        }
        // answerKey null (dữ liệu hỏng) không được làm sập luồng nộp bài
        assertCredit("0", registry.credit(com.pps.smartenglish.exercise.domain.QuestionType.GAP_FILL,
                new GradingInput(null, Set.of()), j("{\"gaps\":{\"1\":\"a\"}}")));
    }
}
