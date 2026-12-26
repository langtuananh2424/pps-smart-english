package com.pps.smartenglish.exercise.grading;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.NullNode;
import com.pps.smartenglish.exercise.domain.QuestionType;
import java.math.BigDecimal;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Tester D-202: câu trả lời sai hình dạng của ba kiểu chọn chấm 0, không ném lỗi; giá trị ngoài bộ của biến thể bị chấm sai. */
class ChoiceStandardGradingEdgeTest {

    private static final ObjectMapper JSON = new ObjectMapper();

    private static JsonNode j(String s) {
        try {
            return JSON.readTree(s);
        } catch (Exception e) {
            throw new IllegalArgumentException(e);
        }
    }

    private final GraderRegistry registry = new GraderRegistry(List.of(new McqGrader(), new MultiChoiceGrader(), new TrueFalseGrader()));

    private static final List<String> MALFORMED = List.of("null", "[]", "[1,2]", "1", "\"x\"", "true", "{}",
            "{\"choiceId\":\"7\"}", "{\"choiceId\":7.5}", "{\"choiceId\":[7]}", "{\"choiceId\":null}",
            "{\"choiceIds\":7}", "{\"choiceIds\":[\"7\"]}", "{\"choiceIds\":[null]}", "{\"choiceIds\":[7.5]}", "{\"choiceIds\":{}}",
            "{\"choiceId\":99999999999999999999}", "{\"value\":1}", "{\"value\":null}", "{\"value\":[\"TRUE\"]}", "{\"value\":{}}");

    @Test
    void malformedAnswersAreZeroForEveryChoiceTypeWithoutThrowing() {
        var choice = new GradingInput(null, Set.of(7L, 8L), j("{\"scoring\":\"PARTIAL\"}"), null);
        var tf = new GradingInput(j("{\"value\":\"TRUE\"}"), Set.of(), null, "TF");
        for (String raw : MALFORMED) {
            JsonNode answer = j(raw);
            for (var type : List.of(QuestionType.CHOICE_ONE, QuestionType.CHOICE_MANY)) {
                BigDecimal credit = assertDoesNotThrow(() -> registry.credit(type, choice, answer), type + " " + raw);
                assertEquals(0, BigDecimal.ZERO.compareTo(credit), type + " " + raw);
            }
            BigDecimal credit = assertDoesNotThrow(() -> registry.credit(QuestionType.TRUE_FALSE, tf, answer), raw);
            assertEquals(0, BigDecimal.ZERO.compareTo(credit), "TRUE_FALSE " + raw);
        }
        assertEquals(0, BigDecimal.ZERO.compareTo(registry.credit(QuestionType.CHOICE_ONE, choice, null)));
        assertEquals(0, BigDecimal.ZERO.compareTo(registry.credit(QuestionType.TRUE_FALSE, tf, NullNode.getInstance())));
    }

    @Test
    void choiceOneAcceptsOnlyAnIntegralChoiceIdAndIgnoresTheMultiShape() {
        var g = new McqGrader();
        var in = new GradingInput(null, Set.of(7L));
        assertTrue(g.isCorrect(in, j("{\"choiceId\":7}")));
        // dạng {choiceIds} cũ của VIDEO_CONNECTIVE không còn được chấm sau V69
        assertFalse(g.isCorrect(in, j("{\"choiceIds\":[7]}")));
        // dữ liệu cũ lỗi có 2 lựa chọn đúng: chọn một trong hai vẫn đúng
        assertTrue(g.isCorrect(new GradingInput(null, Set.of(7L, 8L)), j("{\"choiceId\":8}")));
        assertFalse(g.isCorrect(new GradingInput(null, Set.of()), j("{\"choiceId\":7}")));
    }

    @Test
    void choiceManyPartialAndAllWithDuplicatesAndExtras() {
        var g = new MultiChoiceGrader();
        var partial = new GradingInput(null, Set.of(1L, 2L), null);
        var all = new GradingInput(null, Set.of(1L, 2L), j("{\"scoring\":\"ALL\",\"pick\":2}"));
        assertEquals(0, new BigDecimal("0.5").compareTo(g.credit(partial, j("{\"choiceIds\":[1,1,1]}"))));
        assertEquals(0, BigDecimal.ONE.compareTo(g.credit(partial, j("{\"choiceIds\":[2,1,2]}"))));
        assertEquals(0, new BigDecimal("0.6667").compareTo(g.credit(partial, j("{\"choiceIds\":[1,2,3]}"))));
        assertEquals(0, BigDecimal.ZERO.compareTo(g.credit(all, j("{\"choiceIds\":[1]}"))));
        assertEquals(0, BigDecimal.ZERO.compareTo(g.credit(all, j("{\"choiceIds\":[1,2,3]}"))));
        assertEquals(0, BigDecimal.ONE.compareTo(g.credit(all, j("{\"choiceIds\":[1,2]}"))));
        // pick chỉ để hiển thị, không đổi cách chấm
        assertEquals(g.credit(new GradingInput(null, Set.of(1L, 2L), j("{\"pick\":2}")), j("{\"choiceIds\":[1]}")),
                g.credit(partial, j("{\"choiceIds\":[1]}")));
    }

    @Test
    void trueFalseValueOutsideTheVariantIsWrongEvenIfTheStoredKeyMatches() {
        var g = new TrueFalseGrader();
        // key lỗi (không thuộc biến thể) không được chấm đúng cho học viên đoán đúng giá trị ngoài bộ
        assertFalse(g.isCorrect(new GradingInput(j("{\"value\":\"NOT_GIVEN\"}"), Set.of(), null, "TF"), j("{\"value\":\"NOT_GIVEN\"}")));
        assertFalse(g.isCorrect(new GradingInput(j("{\"value\":\"TRUE\"}"), Set.of(), null, "YNNG"), j("{\"value\":\"TRUE\"}")));
        assertTrue(g.isCorrect(new GradingInput(j("{\"value\":\"NOT_GIVEN\"}"), Set.of(), null, "YNNG"), j("{\"value\":\" not_given \"}")));
        // key cũ {answer} (chưa qua V69) không còn được chấm đúng
        assertFalse(g.isCorrect(new GradingInput(j("{\"answer\":\"TRUE\"}"), Set.of(), null, "TF"), j("{\"value\":\"TRUE\"}")));
        assertFalse(g.isCorrect(new GradingInput(j("{\"value\":\"TRUE\"}"), Set.of(), null, null), j("{\"value\":\"TRUE\"}")));
    }
}
