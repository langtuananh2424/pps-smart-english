package com.pps.smartenglish.exercise.grading;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import java.time.Duration;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** D-202 mục 4.1: chuỗi bệnh lý cho TextMatch và kiểm các grader so mã/id không đổi hành vi. */
class TextMatchEdgeTest {

    private static final JsonNodeFactory F = JsonNodeFactory.instance;
    private static final ObjectMapper JSON = new ObjectMapper();

    private static JsonNode j(String s) {
        try {
            return s == null ? null : JSON.readTree(s.replace('\'', '"'));
        } catch (Exception e) {
            throw new IllegalArgumentException(e);
        }
    }

    private static GradingInput in(String payload, String key) {
        return new GradingInput(j(key), Set.of(), j(payload));
    }

    // Bảng đếm từ dùng chung với Web/src/features/practice/questions/wordCount.tester.test.ts: lệch là học viên thấy cảnh báo khác kết quả chấm.
    @Test
    void wordCountParityTableWithWeb() {
        Object[][] rows = {
            {"Ice   cream . ?", false, 2},
            {"  went.", false, 1},
            {"a . b", false, 3},
            {"a . b", true, 2},
            {"Do ; not .", true, 2},
            {"Do ; not .", false, 3},
            {"Mr. Smith", true, 2},
            {"　x y z\u0085", false, 3},
            {" . , ! ? ; : ", false, 6},
            {" ; ", false, 1},
            {" ; ", true, 0},
            {"😀 ok!", false, 2},
            {"don’t stop", false, 2},
            {"x​y", false, 1}, // zero-width space không phải khoảng trắng ở cả hai phía
        };
        for (Object[] r : rows) {
            assertEquals(r[2], TextMatch.wordCount(TextMatch.normalize((String) r[0], (Boolean) r[1])), "\"" + r[0] + "\" dropPunct=" + r[1]);
        }
    }

    @Test
    void leadingPunctuationIsKeptOnlyTrailingIsDropped() {
        var accepted = F.arrayNode().add("went");
        assertFalse(TextMatch.matches(F.textNode(". went"), accepted));
        assertTrue(TextMatch.matches(F.textNode("went ...!!"), accepted));
    }

    @Test
    void nonTextAnswersAndNonTextAcceptedEntriesNeverMatch() {
        var accepted = F.arrayNode().addNull().add(5).add(F.objectNode().put("x", "five")).add(F.arrayNode().add("five")).add("Five");
        assertTrue(TextMatch.matches(F.textNode("five"), accepted));
        assertFalse(TextMatch.matches(F.textNode("5"), accepted));
        assertFalse(TextMatch.matches(F.numberNode(5), accepted));
        assertFalse(TextMatch.matches(F.nullNode(), accepted));
        assertFalse(TextMatch.matches(F.arrayNode().add("five"), accepted));
        assertFalse(TextMatch.matches(null, accepted));
        assertFalse(TextMatch.matches(F.textNode("five"), null));
        assertFalse(TextMatch.matches(F.textNode("five"), F.textNode("five"))); // accepted không phải mảng
        assertFalse(TextMatch.matches(F.textNode("five"), F.missingNode()));
        assertNull(TextMatch.matchingAnswer("", F.arrayNode().add(""), false));
    }

    @Test
    void emptyAcceptedEntryNeverMatchesEmptyAnswer() {
        var accepted = F.arrayNode().add("").add("   ").add("?!");
        for (String given : new String[] {"", "  ", " ", ".", "!?;:,."}) {
            assertFalse(TextMatch.matches(F.textNode(given), accepted), given);
            assertFalse(TextMatch.matches(F.textNode(given), accepted, true, 5L), given);
        }
    }

    @Test
    void lengthCapCountsUtf16UnitsSoEmojiCountTwice() {
        var accepted = F.arrayNode().add("😀".repeat(1000));
        assertTrue(TextMatch.matches(F.textNode("😀".repeat(1000)), accepted)); // 2000 đơn vị
        assertFalse(TextMatch.matches(F.textNode("😀".repeat(1000) + "."), accepted)); // 2001
        assertEquals("a😀", TextMatch.normalize("A😀!", false)); // cặp surrogate không bị cắt
    }

    @Test
    void exactlyTwoThousandCharsOfWhitespaceIsEmptyAndTwoThousandOneIsRejected() {
        var accepted = F.arrayNode().add("x");
        assertFalse(TextMatch.matches(F.textNode(" ".repeat(2000)), accepted));
        assertTrue(TextMatch.matches(F.textNode(" ".repeat(1999) + "x"), accepted));
        assertFalse(TextMatch.matches(F.textNode(" ".repeat(2000) + "x"), accepted));
    }

    @Test
    void pathologicalLongInputsStayFast() {
        String mixed = " . ,\t!".repeat(400); // 2000 ký tự toàn khoảng trắng và dấu câu
        String words = "a  ".repeat(666);
        var manyAccepted = F.arrayNode();
        for (int i = 0; i < 100; i++) {
            manyAccepted.add(("w" + i + "   ").repeat(120).substring(0, 500));
        }
        // Chỉ bắt backtracking theo cấp số, không đo hiệu năng.
        assertTimeoutPreemptively(Duration.ofSeconds(10), () -> {
            for (int i = 0; i < 200; i++) {
                assertEquals(1200, TextMatch.wordCount(TextMatch.normalize(mixed, false)));
                assertEquals(666, TextMatch.wordCount(TextMatch.normalize(words, false)));
                assertFalse(TextMatch.matches(F.textNode(words), manyAccepted, true, null));
            }
        });
    }

    private static GradingInput gap(String variant, String maxWords, String accepted) {
        return new GradingInput(j("{'gaps':{'1':{'accepted':" + accepted + "}}}"), Set.of(),
                j("{'gaps':[{'id':'1','mode':'TYPE'" + maxWords + "}]}"), variant);
    }

    @Test
    void dictationDropsInnerPunctuationOnBothSides() {
        var g = new GapFillGrader();
        var input = gap("DICTATION", ",'maxWords':3", "['Mr. Smith, hi!']");
        assertTrue(g.isCorrect(input, j("{'gaps':{'1':'mr smith hi'}}")));
        assertTrue(g.isCorrect(input, j("{'gaps':{'1':'MR ; SMITH  :  HI'}}")));
        assertFalse(g.isCorrect(input, j("{'gaps':{'1':'mr-smith hi'}}")));
        assertFalse(g.isCorrect(gap("DICTATION", ",'maxWords':2", "['Mr. Smith, hi!']"), j("{'gaps':{'1':'mr smith hi'}}")));
    }

    @Test
    void gapFillToleratesMissingKeyAndNonIntegerMaxWords() {
        var g = new GapFillGrader();
        assertFalse(g.isCorrect(new GradingInput(null, Set.of(), null), j("{'gaps':{'1':'a'}}")));
        assertTrue(g.isCorrect(gap(null, ",'maxWords':'1'", "['a b']"), j("{'gaps':{'1':'a b'}}"))); // maxWords sai kiểu: bỏ qua
        assertFalse(g.isCorrect(gap(null, ",'maxWords':0", "['a']"), j("{'gaps':{'1':'a'}}")));
    }

    // ---- so mã/id: D-202 PR 4 so nguyên văn, không áp TextMatch ----

    @Test
    void matchSingleComparesIdsVerbatim() {
        var g = new MatchGrader();
        var in = new GradingInput(j("{'option':'A'}"), Set.of(), j("{'item':'x'}"), null);
        assertTrue(g.isCorrect(in, j("{'value':'A'}")));
        assertFalse(g.isCorrect(in, j("{'value':' a '}")));
        assertFalse(g.isCorrect(in, j("{'value':'A.'}")));
    }

    @Test
    void bankGapsAndLetterOrderDoNotUseTextMatch() {
        var bank = new GapFillGrader();
        var in = new GradingInput(j("{'gaps':{'1':{'option':'w1'}}}"), Set.of(), j("{'gaps':[{'id':'1','mode':'BANK'}]}"), null);
        assertTrue(bank.isCorrect(in, j("{'gaps':{'1':'w1'}}")));
        assertFalse(bank.isCorrect(in, j("{'gaps':{'1':' W1 '}}"))); // id hộp từ so nguyên văn
        assertFalse(bank.isCorrect(in, j("{'gaps':{'1':'w1.'}}")));
        var letters = new OrderGrader();
        String p = "{'units':[{'id':'a','text':'o'},{'id':'b','text':'k'}],'join':'NONE'}";
        assertTrue(letters.isCorrect(in(p, "{'accepted':['OK']}"), j("{'order':['a','b']}")));
        assertTrue(letters.isCorrect(in(p, "{'accepted':['ok.']}"), j("{'order':['a','b']}"))); // D-202: ORDER so bằng TextMatch, bỏ dấu câu cuối
    }

    @Test
    void matchBuildAndMatchOptionsCompareExactly() {
        assertFalse(new MatchGrader().isCorrect(in(null, "{'matches':{'1':'a'}}"), j("{'matches':{'1':' a'}}")));
        var order = "{'units':[{'id':'t1','text':'a'},{'id':'t2','text':'b'}],'join':'SPACE'}";
        assertFalse(new OrderGrader().isCorrect(in(order, "{'accepted':['a b']}"), j("{'order':['T1','t2']}"))); // id so nguyên văn
        assertFalse(new MatchGrader().isCorrect(in(null, "{'matches':{'1':'x'}}"), j("{'matches':{'1':'x.'}}")));
    }
}
