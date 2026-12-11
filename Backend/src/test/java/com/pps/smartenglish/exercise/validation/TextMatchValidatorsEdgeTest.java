package com.pps.smartenglish.exercise.validation;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.pps.smartenglish.exercise.grading.TextMatch;
import com.pps.smartenglish.exercise.validation.QuestionDraft.ChoiceDraft;
import com.pps.smartenglish.shared.error.ApiException;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** D-202 mục 4.1: đáp án qua được lúc soạn thì phải khớp được lúc chấm (cùng TextMatch); chuỗi bệnh lý ở accepted. */
class TextMatchValidatorsEdgeTest {

    private static final JsonNodeFactory F = JsonNodeFactory.instance;

    private static final String[] TRICKY = {
        "Don’t stop.", "  ice   cream ;", "Mr. Smith, hi!", "😀 ok", "cà phê sữa đá", "a . b", "x​y", "\"quoted\"",
        "(brackets)", "e.g.", "...wait", "İstanbul",
    };

    private static JsonNode accepted(String... values) {
        var arr = F.arrayNode();
        for (String v : values) {
            arr.add(v);
        }
        return arr;
    }

    private static QuestionDraft typed(Integer maxWords, JsonNode accepted) {
        return typed(maxWords, accepted, null);
    }

    private static QuestionDraft typed(Integer maxWords, JsonNode accepted, String variant) {
        var gap = F.objectNode().put("id", "1").put("mode", "TYPE");
        if (maxWords != null) {
            gap.put("maxWords", maxWords);
        }
        var payload = F.objectNode();
        payload.putArray("gaps").add(gap);
        var key = F.objectNode();
        key.putObject("gaps").putObject("1").set("accepted", accepted);
        return new QuestionDraft(payload, key, List.of(), variant, List.of());
    }

    @Test
    void everyAcceptedAnswerThatPassesComposeCanBeMatchedAtGradeTime() {
        var v = new GapFillValidator();
        for (String variant : new String[] {null, "DICTATION", "SHORT"}) {
            boolean dropPunct = "DICTATION".equals(variant);
            for (String a : TRICKY) {
                var draft = typed(null, accepted(a), variant);
                assertDoesNotThrow(() -> v.validate(draft, Set.of()), a);
                String asStudentTyped = TextMatch.normalize(a, dropPunct);
                assertNotNull(TextMatch.matchingAnswer(asStudentTyped, accepted(a), dropPunct), a);
            }
        }
    }

    @Test
    void maxWordsAtComposeUsesTheSameCountAsGrading() {
        var v = new GapFillValidator();
        // "a . b": chép chính tả đếm 2 từ, dạng thường đếm 3 (dấu đứng riêng vẫn là một "từ").
        assertDoesNotThrow(() -> v.validate(typed(2, accepted("a . b"), "DICTATION"), Set.of()));
        assertThrows(ApiException.class, () -> v.validate(typed(2, accepted("a . b")), Set.of()));
        assertTrue(TextMatch.wordCount(TextMatch.normalize("a . b", false)) > 2);
    }

    @Test
    void acceptedEntriesMustBeNonEmptyStringsWithinLimit() {
        var fill = new GapFillValidator();
        for (JsonNode bad : List.<JsonNode>of(F.arrayNode().addNull(), F.arrayNode().add(5), F.arrayNode().add(F.objectNode()),
                F.arrayNode().add("ok").add(F.arrayNode().add("x")), accepted("x".repeat(JsonRules.TEXT_MAX + 1)), accepted("　  "))) {
            assertThrows(ApiException.class, () -> fill.validate(typed(null, bad), Set.of()), bad.toString());
        }
        assertDoesNotThrow(() -> fill.validate(typed(null, accepted("x".repeat(JsonRules.TEXT_MAX))), Set.of()));
    }

    // D-202 bổ sung: đáp án chỉ là dấu câu (vd sửa "," thành ";") soạn được; dictation bỏ hết dấu nên vẫn bị từ chối.
    @Test
    void punctuationOnlyCorrectionIsAccepted() {
        var spotFix = new PickFixValidators.FixError();
        var payload = F.objectNode();
        payload.putArray("tokens").add("Hi").add(",").add("there");
        var key = F.objectNode().put("position", 1);
        key.set("corrections", accepted(";"));
        assertDoesNotThrow(() -> spotFix.validate(new QuestionDraft(payload, key, List.of()), Set.of()));
        assertDoesNotThrow(() -> new GapFillValidator().validate(typed(null, accepted("?!;:,.")), Set.of()));
        assertThrows(ApiException.class, () -> new GapFillValidator().validate(typed(null, accepted("?!;:,."), "DICTATION"), Set.of()));
    }

    @Test
    void multiChoiceScoringOptionalButStrict() {
        var multi = new MultiChoiceValidator();
        var choices = List.of(new ChoiceDraft("A", "a", null, true, null), new ChoiceDraft("B", "b", null, false, null));
        assertDoesNotThrow(() -> multi.validate(new QuestionDraft(null, null, choices), Set.of()));
        assertDoesNotThrow(() -> multi.validate(new QuestionDraft(F.objectNode().put("scoring", "ALL"), null, choices), Set.of()));
        for (JsonNode p : List.<JsonNode>of(F.objectNode().put("scoring", "partial"), F.objectNode().put("scoring", 1),
                F.objectNode().put("scoring", ""), F.objectNode().put("other", "x"), F.textNode("PARTIAL"))) {
            assertThrows(ApiException.class, () -> multi.validate(new QuestionDraft(p, null, choices), Set.of()), p.toString());
        }
    }
}
