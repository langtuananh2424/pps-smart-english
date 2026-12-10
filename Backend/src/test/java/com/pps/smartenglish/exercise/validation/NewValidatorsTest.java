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

    // ---- FILL_TEXT ----

    private final FillTextValidator fill = new FillTextValidator();

    @Test
    void fillText() {
        ok(fill, d(null, "{\"accepted\":[\"ice cream\",\"gelato\"]}"));
        ok(fill, d("{\"maxWords\":2}", "{\"accepted\":[\"ice cream\"]}"));
        bad(fill, d(null, null));
        bad(fill, d(null, "{\"accepted\":[]}"));
        bad(fill, d(null, "{\"accepted\":[\" \"]}"));
        bad(fill, d(null, "{\"accepted\":\"x\"}"));
        bad(fill, d("{\"maxWords\":0}", "{\"accepted\":[\"x\"]}"));
        bad(fill, d("{\"maxWords\":\"2\"}", "{\"accepted\":[\"x\"]}"));
        bad(fill, d("{\"maxWords\":1}", "{\"accepted\":[\"ice cream\"]}")); // đáp án vượt giới hạn
        bad(fill, d("{\"limit\":1}", "{\"accepted\":[\"x\"]}"));
    }

    @Test
    void fillTextChecksEmptinessAndWordCountAfterNormalization() {
        ok(fill, d("{\"maxWords\":2}", "{\"accepted\":[\"Ice\u00a0\u202f  cream ! ;\"]}"));
        bad(fill, d("{\"maxWords\":1}", "{\"accepted\":[\"Ice\u00a0cream ;\"]}"));
        bad(fill, d(null, "{\"accepted\":[\"\u00a0 \u202f \"]}"));
        ok(fill, d(null, "{\"accepted\":[\"\u00a0 . ? ;\"]}")); // chỉ dấu câu: giữ dấu
    }

    @Test
    void clozeSpotFixAndRewriteRejectOnlyWhitespaceAsSampleAnswer() {
        var cloze = new ClozeValidator();
        String clozePayload = "{\"text\":\"I {1} home\",\"blanks\":[\"1\"]}";
        ok(cloze, d(clozePayload, "{\"blanks\":{\"1\":[\"went.\"]}}"));
        bad(cloze, d(clozePayload, "{\"blanks\":{\"1\":[\"went\",\"  \"]}}"));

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

    // ---- WORD_BANK ----

    private final WordBankValidator bank = new WordBankValidator();
    private static final String PAYLOAD = "{\"text\":\"The {1} chased the {2}.\",\"blanks\":[\"1\",\"2\"],\"words\":[\"cat\",\"mouse\",\"dog\"]}";

    @Test
    void wordBank() {
        ok(bank, d(PAYLOAD, "{\"blanks\":{\"1\":\"dog\",\"2\":\"Cat\"}}"));
        bad(bank, d(PAYLOAD, "{\"blanks\":{\"1\":\"dog\"}}")); // thiếu chỗ trống
        bad(bank, d(PAYLOAD, "{\"blanks\":{\"1\":\"dog\",\"2\":\"fish\"}}")); // từ không có trong hộp
        bad(bank, d(PAYLOAD, "{\"blanks\":{\"1\":\"dog\",\"2\":\"dog\"}}")); // dùng lại khi không cho phép
        bad(bank, d(PAYLOAD.replace("{2}", "x"), "{\"blanks\":{\"1\":\"dog\",\"2\":\"cat\"}}")); // text lệch blanks
        bad(bank, d(PAYLOAD.replace("\"dog\"]", "\"Cat\"]"), "{\"blanks\":{\"1\":\"cat\",\"2\":\"mouse\"}}")); // từ lặp trong hộp
        bad(bank, d(PAYLOAD.substring(0, PAYLOAD.length() - 1) + ",\"allowReuse\":\"yes\"}","{\"blanks\":{\"1\":\"dog\",\"2\":\"cat\"}}"));
        bad(bank, d(null, "{\"blanks\":{\"1\":\"dog\"}}"));
        ok(bank, d(PAYLOAD.substring(0, PAYLOAD.length() - 1) + ",\"allowReuse\":true}", "{\"blanks\":{\"1\":\"dog\",\"2\":\"dog\"}}"));
    }

    // ---- MATCH_OPTIONS ----

    private final MatchOptionsValidator match = new MatchOptionsValidator();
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
        String wk = "{\"blanks\":{\"1\":\"dog\",\"2\":\"cat\"}}";
        for (String m : new String[] {"PARTIAL", "ALL"}) {
            ok(bank, d(PAYLOAD.substring(0, PAYLOAD.length() - 1) + ",\"scoring\":\"" + m + "\"}", wk));
            ok(match, d(MATCH_PAYLOAD.substring(0, MATCH_PAYLOAD.length() - 1) + ",\"scoring\":\"" + m + "\"}", "{\"matches\":{\"q1\":\"A\",\"q2\":\"A\"}}"));
        }
        bad(bank, d(PAYLOAD.substring(0, PAYLOAD.length() - 1) + ",\"scoring\":\"HALF\"}", wk));
        bad(match, d(MATCH_PAYLOAD.substring(0, MATCH_PAYLOAD.length() - 1) + ",\"scoring\":\"HALF\"}", "{\"matches\":{\"q1\":\"A\",\"q2\":\"A\"}}"));
    }
}
