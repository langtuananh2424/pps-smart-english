package com.pps.smartenglish.exercise.validation;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pps.smartenglish.exercise.domain.QuestionType;
import com.pps.smartenglish.exercise.validation.QuestionDraft.ChoiceDraft;
import com.pps.smartenglish.shared.error.ApiException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/** Tester D-202: biên của validator ba kiểu chọn, bổ sung NewValidatorsTest. */
class ChoiceStandardValidationEdgeTest {

    private static final ObjectMapper JSON = new ObjectMapper();

    private static JsonNode j(String s) {
        try {
            return s == null ? null : JSON.readTree(s);
        } catch (Exception e) {
            throw new IllegalArgumentException(e);
        }
    }

    private static ChoiceDraft c(String label, boolean correct) {
        return new ChoiceDraft(label, "text " + label, null, correct, null);
    }

    private final QuestionValidators all = new QuestionValidators(List.of(new McqValidator(), new MultiChoiceValidator(),
            new TrueFalseValidator(), new GapFillValidator()));

    private static final List<ChoiceDraft> ONE = List.of(c("A", true), c("B", false));
    private static final List<ChoiceDraft> MANY = List.of(c("A", true), c("B", false), c("C", true));

    private void ok(QuestionType type, QuestionDraft d) {
        assertDoesNotThrow(() -> all.validate(type, d, Set.of()));
    }

    private String bad(QuestionType type, QuestionDraft d) {
        return assertThrows(ApiException.class, () -> all.validate(type, d, Set.of())).getMessage();
    }

    @Test
    void variantIsRejectedOnChoiceTypesEvenWhenItIsATrueFalseCode() {
        for (String v : List.of("TF", "TFNG", "YNNG", "")) {
            bad(QuestionType.CHOICE_ONE, new QuestionDraft(null, null, ONE, v, List.of()));
            bad(QuestionType.CHOICE_MANY, new QuestionDraft(null, null, MANY, v, List.of()));
            bad(QuestionType.GAP_FILL, new QuestionDraft(j("{\"gaps\":[{\"id\":\"1\",\"mode\":\"TYPE\"}]}"),
                    j("{\"gaps\":{\"1\":{\"accepted\":[\"x\"]}}}"), List.of(), v, List.of()));
        }
    }

    @Test
    void trueFalseVariantIsCaseSensitiveAndBlankIsMissing() {
        String key = "{\"value\":\"TRUE\"}";
        ok(QuestionType.TRUE_FALSE, new QuestionDraft(null, j(key), List.of(), "TF", List.of()));
        for (String v : Arrays.asList(null, "", " ", "tf", "Tf", "TF ", "TRUE_FALSE")) {
            bad(QuestionType.TRUE_FALSE, new QuestionDraft(null, j(key), List.of(), v, List.of()));
        }
    }

    @Test
    void trueFalseRejectsChoicesAndOversizedStatement() {
        bad(QuestionType.TRUE_FALSE, new QuestionDraft(null, j("{\"value\":\"TRUE\"}"), ONE, "TF", List.of()));
        String longText = "x".repeat(JsonRules.TEXT_MAX + 1);
        bad(QuestionType.TRUE_FALSE, new QuestionDraft(j("{\"statement\":\"" + longText + "\"}"), j("{\"value\":\"TRUE\"}"),
                List.of(), "TF", List.of()));
        ok(QuestionType.TRUE_FALSE, new QuestionDraft(j("{\"statement\":\"" + "x".repeat(JsonRules.TEXT_MAX) + "\"}"),
                j("{\"value\":\"TRUE\"}"), List.of(), "TF", List.of()));
        // key cũ {answer} sau V69 không còn hợp lệ
        bad(QuestionType.TRUE_FALSE, new QuestionDraft(null, j("{\"answer\":\"TRUE\"}"), List.of(), "TF", List.of()));
        bad(QuestionType.TRUE_FALSE, new QuestionDraft(null, j("{\"value\":[\"TRUE\"]}"), List.of(), "TF", List.of()));
    }

    @Test
    void topicTagsRejectNullLowercaseAndAcceptTheLimit() {
        bad(QuestionType.CHOICE_ONE, new QuestionDraft(null, null, ONE, null, Arrays.asList("CONNECTIVE", null)));
        bad(QuestionType.CHOICE_ONE, new QuestionDraft(null, null, ONE, null, List.of("connective")));
        bad(QuestionType.CHOICE_ONE, new QuestionDraft(null, null, ONE, null, List.of("Từ nối")));
        bad(QuestionType.CHOICE_ONE, new QuestionDraft(null, null, ONE, null, List.of("")));
        ok(QuestionType.CHOICE_ONE, new QuestionDraft(null, null, ONE, null, null));
        ok(QuestionType.CHOICE_ONE, new QuestionDraft(null, null, ONE, null, List.of()));
        // thẻ áp dụng cho mọi kiểu, không riêng câu chọn
        ok(QuestionType.GAP_FILL, new QuestionDraft(j("{\"gaps\":[{\"id\":\"1\",\"mode\":\"TYPE\"}]}"),
                j("{\"gaps\":{\"1\":{\"accepted\":[\"x\"]}}}"), List.of(), null, List.of("GRAMMAR")));
        List<String> six = new ArrayList<>(List.of("CONNECTIVE", "GRAMMAR", "CONNECTIVE", "GRAMMAR", "CONNECTIVE", "GRAMMAR"));
        bad(QuestionType.CHOICE_ONE, new QuestionDraft(null, null, ONE, null, six));
    }

    @Test
    void choiceOneBoundsOnChoiceCountAndCorrectCount() {
        var ten = IntStream.rangeClosed(1, 10).mapToObj(i -> c(String.valueOf(i), i == 1)).toList();
        ok(QuestionType.CHOICE_ONE, new QuestionDraft(null, null, ten, null, List.of()));
        var twoCorrect = IntStream.rangeClosed(1, 10).mapToObj(i -> c(String.valueOf(i), i <= 2)).toList();
        assertEquals("choices", fieldOf(QuestionType.CHOICE_ONE, new QuestionDraft(null, null, twoCorrect, null, List.of())));
        bad(QuestionType.CHOICE_ONE, new QuestionDraft(null, null, List.of(c("A", false), c("B", false)), null, List.of()));
        // payload rỗng coi như vắng mặt (dữ liệu cũ MCQ/CONNECTIVE_MCQ có thể là {})
        ok(QuestionType.CHOICE_ONE, new QuestionDraft(j("{}"), null, ONE, null, List.of()));
        // payload cũ của VIDEO_CONNECTIVE không còn hợp lệ với CHOICE_ONE
        bad(QuestionType.CHOICE_ONE, new QuestionDraft(j("{\"multiple\":false}"), null, ONE, null, List.of()));
    }

    @Test
    void choiceManyPickBoundsAndChoiceLimit() {
        ok(QuestionType.CHOICE_MANY, new QuestionDraft(j("{\"pick\":2}"), null, MANY, null, List.of()));
        ok(QuestionType.CHOICE_MANY, new QuestionDraft(j("{\"pick\":3}"), null, MANY, null, List.of()));
        for (String pick : List.of("0", "-1", "1", "4", "2147483648", "true", "{}", "[2]")) {
            bad(QuestionType.CHOICE_MANY, new QuestionDraft(j("{\"pick\":" + pick + "}"), null, MANY, null, List.of()));
        }
        var eleven = IntStream.rangeClosed(1, 11).mapToObj(i -> c(String.valueOf(i), i <= 2)).toList();
        bad(QuestionType.CHOICE_MANY, new QuestionDraft(null, null, eleven, null, List.of()));
        // payload cũ của VIDEO_CONNECTIVE (multiple) không lọt vào CHOICE_MANY
        bad(QuestionType.CHOICE_MANY, new QuestionDraft(j("{\"multiple\":true}"), null, MANY, null, List.of()));
    }

    private String fieldOf(QuestionType type, QuestionDraft d) {
        var e = assertThrows(ApiException.class, () -> all.validate(type, d, Set.of()));
        return e.getDetails().keySet().iterator().next();
    }
}
