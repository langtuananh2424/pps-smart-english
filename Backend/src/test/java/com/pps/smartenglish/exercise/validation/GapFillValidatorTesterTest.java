package com.pps.smartenglish.exercise.validation;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pps.smartenglish.exercise.domain.QuestionType;
import com.pps.smartenglish.shared.error.ApiException;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/** Tester D-202: biên và tổ hợp sai của GapFillValidator chưa có ở GapFillValidatorTest. */
class GapFillValidatorTesterTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private final QuestionValidators validators = new QuestionValidators(List.of(new GapFillValidator(), new TrueFalseValidator()));

    private static JsonNode j(String s) {
        try {
            return s == null ? null : JSON.readTree(s.replace('\'', '"'));
        } catch (Exception e) {
            throw new IllegalArgumentException(e);
        }
    }

    private void ok(String variant, String payload, String key) {
        assertDoesNotThrow(() -> validators.validate(QuestionType.GAP_FILL, new QuestionDraft(j(payload), j(key), List.of(), variant, List.of()),
                Set.of()), payload);
    }

    private void bad(String variant, String payload, String key) {
        assertThrows(ApiException.class, () -> validators.validate(QuestionType.GAP_FILL,
                new QuestionDraft(j(payload), j(key), List.of(), variant, List.of()), Set.of()), variant + " " + payload);
    }

    private static final String ONE = "{'gaps':[{'id':'1','mode':'TYPE'}]}";
    private static final String ONE_KEY = "{'gaps':{'1':{'accepted':['x']}}}";

    @Test
    void layoutVariantsCannotUseInlineGaps() {
        for (String v : List.of("SUMMARY", "NOTE", "TABLE", "FLOWCHART", "FORM", "DIAGRAM")) {
            bad(v, ONE, ONE_KEY);
            bad(v, "{'text':'a {1}','gaps':[{'id':'1','mode':'TYPE'}]}", ONE_KEY);
        }
    }

    @Test
    void variantsBelongToTheirOwnType() {
        bad("TFNG", ONE, ONE_KEY);
        for (String v : List.of("SUMMARY", "DICTATION", "SHORT")) {
            assertThrows(ApiException.class, () -> validators.validate(QuestionType.TRUE_FALSE,
                    new QuestionDraft(null, j("{'value':'TRUE'}"), List.of(), v, List.of()), Set.of()), v);
        }
    }

    @Test
    void payloadCannotMixBothApproaches() {
        bad(null, "{'slot':'s1','mode':'TYPE','gaps':[{'id':'1','mode':'TYPE'}]}", "{'accepted':['x']}");
        bad(null, "{'slot':'s1','mode':'TYPE','text':'a'}", "{'accepted':['x']}");
        bad(null, "{'slot':'s1','mode':'TYPE','bank':{'words':[{'id':'w1','text':'a'}]}}", "{'accepted':['x']}");
        bad(null, "{'slot':'s1','mode':'TYPE'}", ONE_KEY); // key Cách A cho câu Cách B
        bad(null, ONE, "{'accepted':['x']}"); // key Cách B cho câu Cách A
        bad(null, "{'slot':1,'mode':'TYPE'}", "{'accepted':['x']}");
        bad(null, "{'gaps':[{'id':1,'mode':'TYPE'}]}", "{'gaps':{'1':{'accepted':['x']}}}"); // id phải là chuỗi
    }

    @Test
    void bankReuseIsCaseInsensitiveAndKeysCannotPointAcrossLists() {
        String bank = "{'text':'{1} {2}','gaps':[{'id':'1','mode':'BANK'},{'id':'2','mode':'BANK'}],"
                + "'bank':{'words':[{'id':'w1','text':'a'},{'id':'w2','text':'b'}]}}";
        bad(null, bank, "{'gaps':{'1':{'option':'w1'},'2':{'option':'W1'}}}");
        String mixed = "{'text':'{1} {2}','gaps':[{'id':'1','mode':'BANK'},"
                + "{'id':'2','mode':'SELECT','options':[{'id':'o1','text':'x'},{'id':'o2','text':'y'}]}],"
                + "'bank':{'words':[{'id':'w1','text':'a'}]}}";
        ok(null, mixed, "{'gaps':{'1':{'option':'w1'},'2':{'option':'o2'}}}");
        bad(null, mixed, "{'gaps':{'1':{'option':'o1'},'2':{'option':'o2'}}}"); // id lựa chọn của chỗ khác không thuộc hộp
        bad(null, mixed, "{'gaps':{'1':{'option':'w1'},'2':{'option':'w1'}}}"); // id từ hộp không thuộc options
        bad(null, mixed.replace("'id':'o1'", "'id':'o 1'"), "{'gaps':{'1':{'option':'w1'},'2':{'option':'o2'}}}");
        bad(null, mixed.replace("{'id':'w1','text':'a'}", "{'id':'w1','text':'a','correct':true}"),
                "{'gaps':{'1':{'option':'w1'},'2':{'option':'o2'}}}"); // không cho trường lạ trong hộp từ
        bad(null, mixed.replace("{'id':'o1','text':'x'}", "{'id':'o1','text':'x','isCorrect':true}"),
                "{'gaps':{'1':{'option':'w1'},'2':{'option':'o2'}}}");
    }

    private static String gaps(int n) {
        String text = IntStream.rangeClosed(1, n).mapToObj(i -> "{g" + i + "}").collect(Collectors.joining(" "));
        String arr = IntStream.rangeClosed(1, n).mapToObj(i -> "{'id':'g" + i + "','mode':'TYPE'}").collect(Collectors.joining(","));
        String key = IntStream.rangeClosed(1, n).mapToObj(i -> "'g" + i + "':{'accepted':['x']}").collect(Collectors.joining(","));
        return "{'text':'" + text + "','gaps':[" + arr + "]}|{'gaps':{" + key + "}}";
    }

    @Test
    void sizeLimits() {
        String[] hundred = gaps(100).split("\\|");
        ok(null, hundred[0], hundred[1]);
        String[] tooMany = gaps(101).split("\\|");
        bad(null, tooMany[0], tooMany[1]);

        String words101 = IntStream.rangeClosed(1, 101).mapToObj(i -> "{'id':'w" + i + "','text':'t" + i + "'}").collect(Collectors.joining(","));
        bad(null, "{'text':'{1}','gaps':[{'id':'1','mode':'BANK'}],'bank':{'words':[" + words101 + "]}}", "{'gaps':{'1':{'option':'w1'}}}");

        bad(null, "{'text':'{1}" + "a".repeat(5000) + "','gaps':[{'id':'1','mode':'TYPE'}]}", ONE_KEY);
        bad(null, "{'gaps':[{'id':'" + "a".repeat(41) + "','mode':'TYPE'}]}", "{'gaps':{'" + "a".repeat(41) + "':{'accepted':['x']}}}");
        String accepted101 = IntStream.rangeClosed(1, 101).mapToObj(i -> "'a" + i + "'").collect(Collectors.joining(","));
        bad(null, ONE, "{'gaps':{'1':{'accepted':[" + accepted101 + "]}}}");
        bad(null, ONE, "{'gaps':{'1':{'accepted':['" + "a".repeat(501) + "']}}}");
        bad(null, "{'gaps':[{'id':'1','mode':'TYPE','label':'x'}],'text':'{1}','extra':1}", ONE_KEY);
        bad("DIAGRAM", "{'slot':'p1','mode':'TYPE','description':'" + "d".repeat(501) + "'}", "{'accepted':['x']}");
        bad("DIAGRAM", "{'slot':'p1','mode':'TYPE','description':'  '}", "{'accepted':['x']}");
    }
}
