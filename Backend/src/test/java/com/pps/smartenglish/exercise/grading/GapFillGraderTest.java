package com.pps.smartenglish.exercise.grading;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.MissingNode;
import com.pps.smartenglish.exercise.domain.QuestionType;
import java.math.BigDecimal;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** D-202: GAP_FILL Cách A (gaps trong câu) và Cách B (slot trong bố cục nhóm), thuần trong bộ nhớ. */
class GapFillGraderTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private final GapFillGrader grader = new GapFillGrader();

    private static JsonNode j(String s) {
        try {
            return s == null ? null : JSON.readTree(s.replace('\'', '"'));
        } catch (Exception e) {
            throw new IllegalArgumentException(e);
        }
    }

    private static JsonNode raw(String s) {
        try {
            return JSON.readTree(s);
        } catch (Exception e) {
            throw new IllegalArgumentException(e);
        }
    }

    private static GradingInput in(String payload, String key) {
        return new GradingInput(j(key), Set.of(), j(payload), null);
    }

    private static GradingInput in(String payload, String key, String variant) {
        return new GradingInput(j(key), Set.of(), j(payload), variant);
    }

    private static void assertCredit(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual), "expected " + expected + " but was " + actual);
    }

    private static final String ONE_GAP = "{'gaps':[{'id':'1','mode':'TYPE','maxWords':2}]}";
    private static final String ONE_KEY = "{'gaps':{'1':{'accepted':['Ice cream','gelato']}}}";

    @Test
    void typedGapIsCaseAndWhitespaceInsensitiveWithManyAccepted() {
        var input = in(ONE_GAP, ONE_KEY);
        assertEquals(QuestionType.GAP_FILL, grader.type());
        assertTrue(grader.isCorrect(input, j("{'gaps':{'1':'ice cream'}}")));
        assertTrue(grader.isCorrect(input, j("{'gaps':{'1':'  ICE    Cream '}}")));
        assertTrue(grader.isCorrect(input, j("{'gaps':{'1':'Gelato'}}")));
        assertFalse(grader.isCorrect(input, j("{'gaps':{'1':'ice-cream'}}")));
        assertFalse(grader.isCorrect(input, j("{'gaps':{'1':''}}")));
        assertFalse(grader.isCorrect(input, j("{'gaps':{'1':'   '}}")));
        assertFalse(grader.isCorrect(input, j("{'gaps':{'1':42}}")));
        assertFalse(grader.isCorrect(input, j("{}")));
        assertFalse(grader.isCorrect(input, MissingNode.getInstance()));
    }

    @Test
    void maxWordsRejectsLongAnswersAndAbsentLimitDoesNot() {
        var limited = in("{'gaps':[{'id':'1','mode':'TYPE','maxWords':1}]}", ONE_KEY);
        assertTrue(grader.isCorrect(limited, j("{'gaps':{'1':'gelato'}}")));
        assertFalse(grader.isCorrect(limited, j("{'gaps':{'1':'ice cream'}}"))); // đúng đáp án nhưng vượt giới hạn
        var free = in("{'gaps':[{'id':'1','mode':'TYPE'}]}", "{'gaps':{'1':{'accepted':['ice cream']}}}");
        assertTrue(grader.isCorrect(free, j("{'gaps':{'1':'ice cream'}}")));
    }

    @Test
    void trailingPunctuationIsIgnoredButInnerPunctuationIsKept() {
        var input = in("{'gaps':[{'id':'1','mode':'TYPE','maxWords':2}]}", "{'gaps':{'1':{'accepted':['WE DON’T.']}}}");
        assertTrue(grader.isCorrect(input, raw("{\"gaps\":{\"1\":\"we don't . !\"}}")));
        assertFalse(grader.isCorrect(input, j("{'gaps':{'1':'we dont'}}")));
        assertFalse(grader.isCorrect(input, raw("{\"gaps\":{\"1\":\"we , don't\"}}")));
        assertFalse(grader.isCorrect(in(ONE_GAP, "{'gaps':{'1':{'accepted':['.']}}}"), j("{'gaps':{'1':'?'}}")));
    }

    @Test
    void dictationDropsAllPunctuationOnlyForThatVariant() {
        var key = "{'gaps':{'1':{'accepted':['It is a nice day.']}}}";
        var payload = "{'gaps':[{'id':'1','mode':'TYPE'}]}";
        var dictation = in(payload, key, "DICTATION");
        assertTrue(grader.isCorrect(dictation, j("{'gaps':{'1':'  IT  is a, nice day!  '}}")));
        assertFalse(grader.isCorrect(dictation, j("{'gaps':{'1':'It is nice day'}}")));
        assertFalse(grader.isCorrect(in(payload, key, null), j("{'gaps':{'1':'IT is a, nice day'}}"))); // biến thể khác giữ dấu giữa câu
        assertFalse(grader.isCorrect(in(payload, "{'gaps':{'1':{'accepted':['.']}}}", "DICTATION"), j("{'gaps':{'1':'?!'}}")));
        assertFalse(grader.isCorrect(dictation, j("{'gaps':{'1':'" + "a".repeat(TextMatch.MAX_CHARS + 1) + "'}}")));
    }

    private static final String CLOZE = "{'scoring':'ALL','gaps':[{'id':'1','mode':'TYPE'},{'id':'2','mode':'TYPE'}]}";
    private static final String CLOZE_KEY = "{'gaps':{'1':{'accepted':['went']},'2':{'accepted':['by bus;']}}}";

    @Test
    void allScoringNormalizesTextAndRequiresEveryGap() {
        var input = in(CLOZE, CLOZE_KEY);
        assertTrue(grader.isCorrect(input, j("{'gaps':{'1':'  Went ','2':'BY   BUS'}}")));
        assertTrue(grader.isCorrect(input, j("{'gaps':{'1':'went.','2':'by bus'}}")));
        assertCredit("1", grader.credit(input, j("{'gaps':{'1':'went.','2':'by bus'}}")));
        assertCredit("0", grader.credit(input, j("{'gaps':{'1':'went.','2':'car'}}")));
        assertCredit("0", grader.credit(input, j("{'gaps':{'1':'went.','2':'by bus','3':'x'}}"))); // thừa chỗ trống
    }

    @Test
    void partialIsTheDefaultAndExtraGapsNeverRaiseCredit() {
        var input = in("{'gaps':[{'id':'1','mode':'TYPE'},{'id':'2','mode':'TYPE'}]}", CLOZE_KEY);
        assertCredit("1", grader.credit(input, j("{'gaps':{'1':'went','2':'by bus'}}")));
        assertCredit("0.5", grader.credit(input, j("{'gaps':{'1':'went','2':'car'}}")));
        assertCredit("0.5", grader.credit(input, j("{'gaps':{'1':'went'}}"))); // thiếu chỗ trống
        assertCredit("0.6667", grader.credit(input, j("{'gaps':{'1':'went','2':'by bus','3':'x'}}"))); // thừa: 2 ÷ 3
        assertCredit("0", grader.credit(input, j("{'gaps':[]}")));
        assertFalse(Credit.isFull(grader.credit(input, j("{'gaps':{'1':'went','2':'by bus','3':'x'}}"))));
        assertFalse(grader.isCorrect(input, j("{'gaps':{'1':'went'}}")));
    }

    private static final String BANK = "{'text':'The {1} sat on the {2}.','gaps':[{'id':'1','mode':'BANK'},{'id':'2','mode':'BANK'}],"
            + "'bank':{'words':[{'id':'w1','text':'cat'},{'id':'w2','text':'mat'}],'reuse':false}}";
    private static final String BANK_KEY = "{'gaps':{'1':{'option':'w1'},'2':{'option':'w2'}}}";

    @Test
    void bankGapsCompareOptionIds() {
        var input = in(BANK, BANK_KEY);
        assertTrue(grader.isCorrect(input, j("{'gaps':{'2':'w2','1':'w1'}}")));
        assertFalse(grader.isCorrect(input, j("{'gaps':{'2':' W2 ','1':'w1'}}"))); // id so nguyên văn (D-202)
        assertFalse(grader.isCorrect(input, j("{'gaps':{'1':'w1'}}"))); // thiếu chỗ trống
        assertFalse(grader.isCorrect(input, j("{'gaps':{'1':'w1','2':'w2','3':'w1'}}"))); // thừa
        assertFalse(grader.isCorrect(input, j("{'gaps':{'1':'w2','2':'w1'}}"))); // đảo
        assertFalse(grader.isCorrect(input, j("{'gaps':{'1':'w1','2':5}}")));
        assertFalse(grader.isCorrect(input, j("{'gaps':[]}")));
        assertCredit("0.5", grader.credit(input, j("{'gaps':{'1':'w1','2':'x'}}")));
        assertCredit("0", grader.credit(input, j("{'gaps':{'1':'w2','2':'w1'}}")));
        assertCredit("0", grader.credit(in("{'scoring':'ALL'," + BANK.substring(1), BANK_KEY), j("{'gaps':{'1':'w1','2':'x'}}")));
    }

    @Test
    void selectAndMixedModesInOneQuestion() {
        var payload = "{'text':'I {1} to school but {2}.','gaps':[{'id':'1','mode':'TYPE','maxWords':1},"
                + "{'id':'2','mode':'SELECT','options':[{'id':'a','text':'go'},{'id':'b','text':'went'}]}]}";
        var key = "{'gaps':{'1':{'accepted':['go','walk']},'2':{'option':'b'}}}";
        var input = in(payload, key);
        assertTrue(grader.isCorrect(input, j("{'gaps':{'1':'Walk','2':'b'}}")));
        assertFalse(grader.isCorrect(input, j("{'gaps':{'1':'Walk','2':'B'}}")));
        assertCredit("0.5", grader.credit(input, j("{'gaps':{'1':'walk','2':'a'}}")));
        assertCredit("0.5", grader.credit(input, j("{'gaps':{'1':'walk away','2':'b'}}"))); // vượt maxWords của chỗ 1
    }

    @Test
    void slottedQuestionsGradeTheValue() {
        var typed = in("{'slot':'s1','mode':'TYPE','maxWords':2}", "{'accepted':['the dam','Dam']}", "FORM");
        assertTrue(grader.isCorrect(typed, j("{'value':'  THE   Dam '}")));
        assertTrue(grader.isCorrect(typed, j("{'value':'dam.'}")));
        assertFalse(grader.isCorrect(typed, j("{'value':'the old dam'}")));
        assertFalse(grader.isCorrect(typed, j("{'value':'the, dam'}")));
        assertFalse(grader.isCorrect(typed, j("{'value':5}")));
        assertFalse(grader.isCorrect(typed, j("{'text':'dam'}")));
        assertFalse(grader.isCorrect(typed, MissingNode.getInstance()));
        assertFalse(grader.isCorrect(in("{'slot':'s1','mode':'TYPE','maxWords':1}", "{'accepted':['the dam']}"), j("{'value':'the dam'}")));
        var select = in("{'slot':'s1','mode':'SELECT','options':[{'id':'A','text':'x'},{'id':'B','text':'y'}]}", "{'option':'B'}");
        assertTrue(grader.isCorrect(select, j("{'value':'B'}")));
        assertFalse(grader.isCorrect(select, j("{'value':' b '}")));
        assertFalse(grader.isCorrect(select, j("{'value':'A'}")));
        var bank = in("{'slot':'s1','mode':'BANK'}", "{'option':'w2'}", "SUMMARY");
        assertTrue(grader.isCorrect(bank, j("{'value':'w2'}")));
        assertFalse(grader.isCorrect(bank, j("{'value':'W2'}")));
        assertFalse(grader.isCorrect(bank, j("{'value':'w3'}")));
        assertFalse(grader.isCorrect(bank, j("{'value':4}")));
    }

    @Test
    void slottedAnswersKeepInnerPunctuation() {
        // chỉ DICTATION bỏ dấu giữa câu, mà DICTATION chỉ có Cách A
        var input = in("{'slot':'s1','mode':'TYPE'}", "{'accepted':['a b']}", "FORM");
        assertFalse(grader.isCorrect(input, j("{'value':'a, b'}")));
    }

    @Test
    void creditAndIsCorrectAgree() {
        for (String scoring : new String[] {"", "'scoring':'ALL',"}) {
            var input = in("{" + scoring + "'gaps':[{'id':'1','mode':'TYPE'},{'id':'2','mode':'TYPE'}]}", CLOZE_KEY);
            for (String a : new String[] {"{}", "{'gaps':{}}", "{'gaps':{'1':'went'}}", "{'gaps':{'1':'went','2':'by bus'}}",
                    "{'gaps':{'1':'went','2':'by bus','3':'x'}}", "{'gaps':{'2':'by bus'}}", "{'gaps':[1]}"}) {
                assertEquals(grader.isCorrect(input, j(a)), Credit.isFull(grader.credit(input, j(a))), scoring + a);
            }
        }
    }

    @Test
    void malformedPayloadOrKeyIsWrongNotAnError() {
        assertFalse(grader.isCorrect(new GradingInput(null, Set.of()), j("{'gaps':{'1':'a'}}")));
        assertFalse(grader.isCorrect(in(null, ONE_KEY), j("{'gaps':{'1':'ice cream'}}")));
        assertFalse(grader.isCorrect(in(ONE_GAP, null), j("{'gaps':{'1':'ice cream'}}")));
        assertFalse(grader.isCorrect(in(ONE_GAP, "{'gaps':{}}"), j("{'gaps':{}}")));
        assertCredit("0", grader.credit(in(ONE_GAP, "{'gaps':{}}"), j("{'gaps':{}}")));
        assertCredit("0", grader.credit(in(null, ONE_KEY), j("{'gaps':{'1':'ice cream'}}")));
        var registry = new GraderRegistry(java.util.List.of(grader));
        assertTrue(registry.isAutoGraded(QuestionType.GAP_FILL));
        assertCredit("0", registry.credit(QuestionType.GAP_FILL, new GradingInput(null, Set.of()), j("{'gaps':{'1':'a'}}")));
    }
}
