package com.pps.smartenglish.exercise.validation;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pps.smartenglish.exercise.validation.QuestionDraft.ChoiceDraft;
import com.pps.smartenglish.shared.error.ApiException;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** FR-EX-04/05: payload/answerKey thiếu hoặc sai bị từ chối khi tạo câu. */
class NewValidatorsTest {

    private static final ObjectMapper JSON = new ObjectMapper();

    private static JsonNode j(String s) {
        try {
            return s == null ? null : JSON.readTree(s);
        } catch (Exception e) {
            throw new IllegalArgumentException(e);
        }
    }

    private static QuestionDraft d(String payload, String key) {
        return new QuestionDraft(j(payload), j(key), List.of());
    }

    private static void ok(QuestionValidator v, QuestionDraft d) {
        assertDoesNotThrow(() -> v.validate(d, Set.of()));
    }

    private static void bad(QuestionValidator v, QuestionDraft d) {
        assertThrows(ApiException.class, () -> v.validate(d, Set.of()));
    }

    private static ChoiceDraft c(String label, boolean correct) {
        return new ChoiceDraft(label, "text " + label, null, correct, null);
    }

    // ---- CHOICE_MANY ----

    private final MultiChoiceValidator multi = new MultiChoiceValidator();

    @Test
    void multiChoice() {
        ok(multi, new QuestionDraft(null, null, List.of(c("A", true), c("B", true), c("C", false))));
        ok(multi, new QuestionDraft(j("{}"), null, List.of(c("A", true), c("B", false))));
        ok(multi, new QuestionDraft(j("{\"scoring\":\"PARTIAL\"}"), null, List.of(c("A", true), c("B", false))));
        ok(multi, new QuestionDraft(j("{\"scoring\":\"ALL\"}"), null, List.of(c("A", true), c("B", false))));
        bad(multi, new QuestionDraft(null, null, List.of(c("A", true)))); // dưới 2 lựa chọn
        bad(multi, new QuestionDraft(null, null, List.of(c("A", false), c("B", false)))); // không có đáp án đúng
        bad(multi, new QuestionDraft(null, null, List.of(c("A", true), c("B", true)))); // không có lựa chọn sai
        bad(multi, new QuestionDraft(null, null, List.of(c("A", true), c("A", false)))); // nhãn lặp
        bad(multi, new QuestionDraft(j("{\"scoring\":\"HALF\"}"), null, List.of(c("A", true), c("B", false))));
        bad(multi, new QuestionDraft(j("{\"scoring\":null}"), null, List.of(c("A", true), c("B", false))));
        bad(multi, new QuestionDraft(j("{\"x\":1}"), null, List.of(c("A", true), c("B", false))));
        bad(multi, new QuestionDraft(null, j("{\"a\":1}"), List.of(c("A", true), c("B", false)))); // không có answerKey
    }

    // ---- TRUE_FALSE ----

    private final TrueFalseValidator tf = new TrueFalseValidator();

    @Test
    void trueFalse() {
        ok(tf, tfDraft("TF", null, "{\"value\":\"FALSE\"}"));
        ok(tf, tfDraft("TFNG", "{\"statement\":\"The sky is blue.\"}", "{\"value\":\"NOT_GIVEN\"}"));
        ok(tf, tfDraft("YNNG", null, "{\"value\":\"YES\"}"));
        ok(tf, tfDraft("YNNG", "{\"statement\":\"x\"}", "{\"value\":\"NO\"}"));
        bad(tf, tfDraft(null, null, "{\"value\":\"TRUE\"}"));
        bad(tf, tfDraft("TFYN", null, "{\"value\":\"TRUE\"}"));
        bad(tf, tfDraft("TF", "{\"options\":[\"FALSE\",\"TRUE\"]}", "{\"value\":\"TRUE\"}"));
        bad(tf, tfDraft("TF", null, "{\"value\":\"NOT_GIVEN\"}"));
        bad(tf, tfDraft("TFNG", "{\"statement\":\"x\"}", "{\"value\":\"YES\"}"));
        bad(tf, tfDraft("TFNG", null, "{\"value\":\"true\"}"));
        bad(tf, tfDraft("YNNG", null, "{\"value\":\"TRUE\"}"));
        bad(tf, tfDraft("TF", null, null));
        bad(tf, tfDraft("TF", "{\"statement\":\"x\",\"answer\":\"TRUE\"}", "{\"value\":\"TRUE\"}"));
        bad(tf, tfDraft("TF", "{\"statement\":12}", "{\"value\":\"TRUE\"}"));
    }

    private static QuestionDraft tfDraft(String variant, String payload, String key) {
        return new QuestionDraft(j(payload), j(key), List.of(), variant, List.of());
    }

    @Test
    void choiceOneRequiresExactlyOneCorrectAndNoConfiguration() {
        var one = new McqValidator();
        var valid = List.of(c("A", true), c("B", false));
        ok(one, new QuestionDraft(null, null, valid));
        bad(one, new QuestionDraft(j("{\"shuffle\":true}"), null, valid));
        bad(one, new QuestionDraft(null, null, List.of(c("A", true), c("B", true))));
        bad(one, new QuestionDraft(null, null, List.of(c("A", true))));
        var tooMany = java.util.stream.IntStream.rangeClosed(1, 11).mapToObj(i -> c(String.valueOf(i), i == 1)).toList();
        bad(one, new QuestionDraft(null, null, tooMany));
    }

    @Test
    void multiChoicePickMustBeAnIntegerBetweenTwoAndChoiceCount() {
        var choices = List.of(c("A", true), c("B", false), c("C", true));
        ok(multi, new QuestionDraft(j("{\"scoring\":\"ALL\",\"pick\":3}"), null, choices));
        for (String pick : List.of("1", "4", "2.5", "\"2\"", "null")) {
            bad(multi, new QuestionDraft(j("{\"pick\":" + pick + "}"), null, choices));
        }
    }

    @Test
    void choiceRegistryRejectsVariantsOutsideTrueFalseAndInvalidTopicTags() {
        var one = new McqValidator();
        var validators = new QuestionValidators(List.of(one));
        var choices = List.of(c("A", true), c("B", false));
        assertDoesNotThrow(() -> validators.validate(one.type(),
                new QuestionDraft(null, null, choices, null, List.of("CONNECTIVE", "GRAMMAR")), Set.of()));
        assertThrows(ApiException.class, () -> validators.validate(one.type(),
                new QuestionDraft(null, null, choices, "TF", List.of()), Set.of()));
        for (var tags : List.of(List.of("UNKNOWN"), List.of("GRAMMAR", "GRAMMAR"), java.util.Collections.nCopies(6, "GRAMMAR"))) {
            assertThrows(ApiException.class, () -> validators.validate(one.type(),
                    new QuestionDraft(null, null, choices, null, tags), Set.of()));
        }
    }

    @Test
    void spotFixAndRewriteRejectOnlyWhitespaceAsSampleAnswer() {
        var spotFix = new TokenValidators.SpotFix();
        String spotPayload = "{\"tokens\":[\"We\",\"goes\"]}";
        ok(spotFix, d(spotPayload, "{\"position\":1,\"corrections\":[\"go!\"]}"));
        bad(spotFix, d(spotPayload, "{\"position\":1,\"corrections\":[\"    \"]}"));

        var rewrite = new RewriteValidators.Connective();
        String rewritePayload = "{\"sentence\":\"We are leaving.\",\"requiredWord\":\"because\"}";
        ok(rewrite, d(rewritePayload, "{\"acceptedAnswers\":[\"We are leaving because it is late.\"]}"));
        ok(rewrite, d(rewritePayload, null));
        bad(rewrite, d(rewritePayload, "{\"acceptedAnswers\":[\"    \"]}"));
    }

    // ---- MATCH Cách A ----

    private final MatchValidator match = new MatchValidator();
    private static final String MATCH_PAYLOAD = "{\"items\":[{\"id\":\"q1\",\"text\":\"x\"},{\"id\":\"q2\",\"text\":\"y\"}],"
            + "\"options\":[{\"id\":\"A\",\"text\":\"one\"},{\"id\":\"B\",\"text\":\"two\"}]}";

    @Test
    void matchOptions() {
        ok(match, d(MATCH_PAYLOAD, "{\"matches\":{\"q1\":\"A\",\"q2\":\"A\"}}")); // lặp lựa chọn hợp lệ
        bad(match, d(MATCH_PAYLOAD, "{\"matches\":{\"q1\":\"A\"}}"));
        bad(match, d(MATCH_PAYLOAD, "{\"matches\":{\"q1\":\"A\",\"q2\":\"Z\"}}"));
        bad(match, d(MATCH_PAYLOAD, "{\"matches\":{\"q1\":\"A\",\"q2\":\"A\",\"q3\":\"B\"}}"));
        bad(match, d(MATCH_PAYLOAD, null));
        bad(match, d(null, "{\"matches\":{\"q1\":\"A\"}}"));
        bad(match, d(MATCH_PAYLOAD.replace("\"id\":\"B\"", "\"id\":\"A\""), "{\"matches\":{\"q1\":\"A\",\"q2\":\"A\"}}")); // id lặp
        bad(match, d(MATCH_PAYLOAD.replace(",{\"id\":\"B\",\"text\":\"two\"}", ""), "{\"matches\":{\"q1\":\"A\",\"q2\":\"A\"}}")); // dưới 2 lựa chọn
    }

    @Test
    void scoringModeAcceptedOnlyAsPartialOrAll() {
        for (String m : new String[] {"PARTIAL", "ALL"}) {
            ok(match, d(MATCH_PAYLOAD.substring(0, MATCH_PAYLOAD.length() - 1) + ",\"scoring\":\"" + m + "\"}", "{\"matches\":{\"q1\":\"A\",\"q2\":\"A\"}}"));
        }
        bad(match, d(MATCH_PAYLOAD.substring(0, MATCH_PAYLOAD.length() - 1) + ",\"scoring\":\"HALF\"}", "{\"matches\":{\"q1\":\"A\",\"q2\":\"A\"}}"));
    }

    @Test
    void reuseMustBeBoolean() {
        String base = MATCH_PAYLOAD.substring(0, MATCH_PAYLOAD.length() - 1);
        ok(match, d(base + ",\"reuse\":true}", "{\"matches\":{\"q1\":\"A\",\"q2\":\"A\"}}"));
        ok(match, d(base + ",\"reuse\":false}", "{\"matches\":{\"q1\":\"A\",\"q2\":\"A\"}}")); // reuse không chặn key lặp
        bad(match, d(base + ",\"reuse\":\"yes\"}", "{\"matches\":{\"q1\":\"A\",\"q2\":\"A\"}}"));
    }

    @Test
    void displayAcceptsOnlyLinesOrButtons() {
        String base = MATCH_PAYLOAD.substring(0, MATCH_PAYLOAD.length() - 1);
        String key = "{\"matches\":{\"q1\":\"A\",\"q2\":\"B\"}}";
        ok(match, d(base + ",\"display\":\"LINES\"}", key));
        ok(match, d(base + ",\"display\":\"BUTTONS\"}", key));
        bad(match, d(base + ",\"display\":\"GRID\"}", key));
    }

    @Test
    void optionIdsAreCaseSensitive() {
        String payload = MATCH_PAYLOAD.replace("\"id\":\"B\"", "\"id\":\"a\"");
        ok(match, d(payload, "{\"matches\":{\"q1\":\"A\",\"q2\":\"a\"}}"));
        bad(match, d(MATCH_PAYLOAD, "{\"matches\":{\"q1\":\"a\",\"q2\":\"A\"}}"));
    }
}
