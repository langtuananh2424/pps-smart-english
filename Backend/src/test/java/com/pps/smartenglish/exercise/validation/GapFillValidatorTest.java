package com.pps.smartenglish.exercise.validation;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pps.smartenglish.exercise.domain.QuestionType;
import com.pps.smartenglish.shared.error.ApiException;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** D-202: GAP_FILL Cách A (gaps trong câu), Cách B (slot trong bố cục) và biến thể. */
class GapFillValidatorTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private final GapFillValidator v = new GapFillValidator();

    private static JsonNode j(String s) {
        try {
            return s == null ? null : JSON.readTree(s.replace('\'', '"'));
        } catch (Exception e) {
            throw new IllegalArgumentException(e);
        }
    }

    private void ok(String variant, String payload, String key) {
        assertDoesNotThrow(() -> v.validate(new QuestionDraft(j(payload), j(key), List.of(), variant, List.of()), Set.of()), payload);
    }

    private void bad(String variant, String payload, String key) {
        assertThrows(ApiException.class, () -> v.validate(new QuestionDraft(j(payload), j(key), List.of(), variant, List.of()), Set.of()), payload);
    }

    private static final String ONE = "{'gaps':[{'id':'1','mode':'TYPE'}]}";
    private static final String ONE_KEY = "{'gaps':{'1':{'accepted':['ice cream','gelato']}}}";

    @Test
    void typesGapFill() {
        assertDoesNotThrow(() -> new QuestionValidators(List.of(v)).validate(QuestionType.GAP_FILL,
                new QuestionDraft(j(ONE), j(ONE_KEY), List.of(), null, List.of("GRAMMAR")), Set.of()));
    }

    // ---- Cách A: một chỗ trống không có text ----

    @Test
    void singleGapWithoutText() {
        ok(null, ONE, ONE_KEY);
        ok(null, "{'gaps':[{'id':'1','mode':'TYPE','maxWords':2}]}", ONE_KEY);
        bad(null, null, ONE_KEY);
        bad(null, ONE, null);
        bad(null, "{'gaps':[]}", ONE_KEY);
        bad(null, "{'gaps':[{'id':'2','mode':'TYPE'}]}", "{'gaps':{'2':{'accepted':['x']}}}"); // không text thì id phải là 1
        bad(null, "{'gaps':[{'id':'1','mode':'TYPE'},{'id':'2','mode':'TYPE'}]}", "{'gaps':{'1':{'accepted':['x']},'2':{'accepted':['x']}}}");
        bad(null, "{'gaps':[{'id':'1','mode':'TYPE','maxWords':0}]}", ONE_KEY);
        bad(null, "{'gaps':[{'id':'1','mode':'TYPE','maxWords':'2'}]}", ONE_KEY);
        bad(null, "{'gaps':[{'id':'1','mode':'TYPE','maxWords':1}]}", ONE_KEY); // đáp án vượt giới hạn
        bad(null, "{'gaps':[{'id':'1','mode':'TYPE'}],'limit':1}", ONE_KEY);
    }

    @Test
    void acceptedAnswersAreChecked() {
        bad(null, ONE, "{'gaps':{'1':{'accepted':[]}}}");
        bad(null, ONE, "{'gaps':{'1':{'accepted':[' ']}}}");
        bad(null, ONE, "{'gaps':{'1':{'accepted':'x'}}}");
        bad(null, ONE, "{'gaps':{'1':{'option':'x'}}}"); // sai trường cho chế độ gõ
        bad(null, ONE, "{'gaps':{'1':['x']}}");
        bad(null, ONE, "{'gaps':{}}");
        bad(null, ONE, "{'gaps':{'1':{'accepted':['x']},'2':{'accepted':['x']}}}");
        bad(null, ONE, "{'accepted':['x']}");
        ok(null, "{'gaps':[{'id':'1','mode':'TYPE','maxWords':2}]}", "{'gaps':{'1':{'accepted':['Ice    cream ! ;']}}}");
        bad(null, "{'gaps':[{'id':'1','mode':'TYPE','maxWords':1}]}", "{'gaps':{'1':{'accepted':['Ice cream ;']}}}");
        bad(null, ONE, "{'gaps':{'1':{'accepted':['    ']}}}");
        ok(null, ONE, "{'gaps':{'1':{'accepted':['  . ? ;']}}}"); // chỉ dấu câu: giữ dấu
    }

    // ---- Cách A: nhiều chỗ trống, chọn trong danh sách, hộp từ ----

    private static final String CLOZE = "{'text':'I {1} home but {2} out.','gaps':[{'id':'1','mode':'TYPE','label':'Từ nối'},{'id':'2','mode':'TYPE'}]}";
    private static final String CLOZE_KEY = "{'gaps':{'1':{'accepted':['stayed.']},'2':{'accepted':['went']}}}";

    @Test
    void textPlaceholdersMatchGaps() {
        ok(null, CLOZE, CLOZE_KEY);
        bad(null, CLOZE.replace("{2}", "x"), CLOZE_KEY); // text thiếu chỗ trống
        bad(null, CLOZE.replace("{2} out", "{2} {3} out"), CLOZE_KEY); // text thừa chỗ trống
        bad(null, CLOZE.replace("'id':'2'", "'id':'1'"), CLOZE_KEY); // id lặp
        bad(null, CLOZE.replace("'id':'2'", "'id':'a b'"), CLOZE_KEY); // id sai ký tự
        bad(null, CLOZE.replace("'label':'Từ nối'", "'label':' '"), CLOZE_KEY);
        bad(null, CLOZE.replace("'label':'Từ nối'", "'label':'" + "x".repeat(101) + "'"), CLOZE_KEY);
        bad(null, CLOZE.replace("'text':'I {1} home but {2} out.'", "'text':''"), CLOZE_KEY);
        bad(null, CLOZE, "{'gaps':{'1':{'accepted':['stayed']}}}"); // thiếu đáp án chỗ 2
    }

    private static final String SELECT = "{'text':'She {1} to school.','gaps':[{'id':'1','mode':'SELECT','options':[{'id':'a','text':'go'},{'id':'b','text':'goes'}]}]}";

    @Test
    void selectGapsNeedTheirOwnOptions() {
        ok(null, SELECT, "{'gaps':{'1':{'option':'b'}}}");
        bad(null, SELECT, "{'gaps':{'1':{'option':'B'}}}"); // D-202: id lựa chọn so nguyên văn
        bad(null, SELECT, "{'gaps':{'1':{'option':'z'}}}"); // không thuộc options
        bad(null, SELECT, "{'gaps':{'1':{'accepted':['goes']}}}");
        bad(null, SELECT.replace(",{'id':'b','text':'goes'}", ""), "{'gaps':{'1':{'option':'a'}}}"); // dưới 2 lựa chọn
        bad(null, SELECT.replace("'id':'b'", "'id':'A'"), "{'gaps':{'1':{'option':'a'}}}"); // id lặp không phân biệt hoa thường
        bad(null, SELECT.replace("'mode':'SELECT','options'", "'mode':'TYPE','options'"), "{'gaps':{'1':{'accepted':['x']}}}"); // options ở chỗ gõ
        bad(null, SELECT.replace("'mode':'SELECT',", "'mode':'SELECT','maxWords':1,"), "{'gaps':{'1':{'option':'a'}}}");
        String eleven = "[" + String.join(",", java.util.stream.IntStream.rangeClosed(1, 11).mapToObj(i -> "{'id':'o" + i + "','text':'t'}").toList()) + "]";
        bad(null, "{'text':'{1}','gaps':[{'id':'1','mode':'SELECT','options':" + eleven + "}]}", "{'gaps':{'1':{'option':'o1'}}}");
        bad(null, SELECT.replace("'mode':'SELECT'", "'mode':'PICK'"), "{'gaps':{'1':{'option':'a'}}}");
    }

    private static final String BANK = "{'text':'The {1} chased the {2}.','gaps':[{'id':'1','mode':'BANK'},{'id':'2','mode':'BANK'}],"
            + "'bank':{'words':[{'id':'w1','text':'cat'},{'id':'w2','text':'mouse'},{'id':'w3','text':'dog'}]}}";

    @Test
    void bankGaps() {
        ok(null, BANK, "{'gaps':{'1':{'option':'w3'},'2':{'option':'w1'}}}");
        bad(null, BANK, "{'gaps':{'1':{'option':'w3'},'2':{'option':'w3'}}}"); // dùng lại khi reuse = false
        ok(null, BANK.replace("]}}", "],'reuse':true}}"), "{'gaps':{'1':{'option':'w3'},'2':{'option':'w3'}}}");
        bad(null, BANK, "{'gaps':{'1':{'option':'w3'},'2':{'option':'w9'}}}"); // không có trong hộp
        bad(null, BANK, "{'gaps':{'1':{'option':'w3'},'2':{'accepted':['cat']}}}");
        bad(null, BANK.replace(",'bank':{'words':[{'id':'w1','text':'cat'},{'id':'w2','text':'mouse'},{'id':'w3','text':'dog'}]}", ""),
                "{'gaps':{'1':{'option':'w3'},'2':{'option':'w1'}}}"); // thiếu hộp từ
        bad(null, BANK.replace("'text':'dog'", "'text':'Cat'"), "{'gaps':{'1':{'option':'w3'},'2':{'option':'w1'}}}"); // chữ lặp trong hộp
        bad(null, BANK.replace("'id':'w3'", "'id':'W1'"), "{'gaps':{'1':{'option':'w1'},'2':{'option':'w2'}}}"); // id lặp
        bad(null, BANK.replace("]}}", "],'reuse':'yes'}}"), "{'gaps':{'1':{'option':'w3'},'2':{'option':'w1'}}}");
        bad(null, CLOZE.substring(0, CLOZE.length() - 1) + ",'bank':{'words':[{'id':'w1','text':'a'}]}}", CLOZE_KEY); // hộp từ khi không có chỗ BANK
    }

    @Test
    void scoringIsPartialOrAll() {
        for (String m : new String[] {"PARTIAL", "ALL"}) {
            ok(null, BANK.substring(0, BANK.length() - 1) + ",'scoring':'" + m + "'}", "{'gaps':{'1':{'option':'w3'},'2':{'option':'w1'}}}");
        }
        bad(null, BANK.substring(0, BANK.length() - 1) + ",'scoring':'HALF'}", "{'gaps':{'1':{'option':'w3'},'2':{'option':'w1'}}}");
    }

    // ---- biến thể ----

    @Test
    void variantsOfApproachA() {
        ok("DICTATION", ONE, "{'gaps':{'1':{'accepted':['I am here.']}}}");
        bad("DICTATION", ONE, "{'gaps':{'1':{'accepted':['...']}}}"); // rỗng sau khi bỏ mọi dấu câu
        ok("DICTATION", "{'gaps':[{'id':'1','mode':'TYPE','maxWords':3}]}", "{'gaps':{'1':{'accepted':['I    am ; here.']}}}");
        bad("DICTATION", "{'gaps':[{'id':'1','mode':'TYPE','maxWords':2}]}", "{'gaps':{'1':{'accepted':['I am here.']}}}");
        ok("SENTENCE", "{'text':'The dam was built in {1}.','gaps':[{'id':'1','mode':'TYPE'}]}", ONE_KEY);
        ok("SHORT", ONE, ONE_KEY);
        bad("SENTENCE", "{'slot':'s1','mode':'TYPE'}", "{'accepted':['x']}"); // Cách B không dùng cho SENTENCE
        bad("SHORT", "{'slot':'s1','mode':'TYPE'}", "{'accepted':['x']}");
        // chép chính tả: đúng một chỗ trống gõ chữ
        bad("DICTATION", "{'text':'A {1} and {2}','gaps':[{'id':'1','mode':'TYPE'},{'id':'2','mode':'TYPE'}]}",
                "{'gaps':{'1':{'accepted':['a']},'2':{'accepted':['b']}}}");
        bad("DICTATION", "{'text':'A {1}','gaps':[{'id':'1','mode':'SELECT','options':[{'id':'o1','text':'a'},{'id':'o2','text':'b'}]}]}",
                "{'gaps':{'1':{'option':'o1'}}}");
        bad("DICTATION", "{'slot':'s1','mode':'TYPE'}", "{'accepted':['x']}");
        bad("TF", ONE, ONE_KEY);
        bad("", ONE, ONE_KEY);
        bad("dictation", ONE, ONE_KEY);
    }

    // ---- Cách B ----

    @Test
    void slottedQuestions() {
        for (String variant : new String[] {null, "SUMMARY", "NOTE", "TABLE", "FLOWCHART", "FORM"}) {
            ok(variant, "{'slot':'q1','mode':'TYPE'}", "{'accepted':['dam']}");
            ok(variant, "{'slot':'q1','mode':'TYPE','maxWords':2}", "{'accepted':['the dam','dam']}");
            ok(variant, "{'slot':'q1','mode':'TYPE','maxWords':2}", "{'accepted':['the  dam . !']}");
            bad(variant, "{'slot':'q1','mode':'TYPE','maxWords':1}", "{'accepted':['the dam']}");
            bad(variant, "{'slot':'q1','mode':'TYPE'}", "{'accepted':['   ']}");
            bad(variant, "{'slot':'q1','mode':'TYPE'}", "{'accepted':[]}");
            bad(variant, "{'slot':'q1','mode':'TYPE'}", "{'answer':'dam'}");
            bad(variant, "{'slot':'q1'}", "{'accepted':['dam']}"); // thiếu mode
            bad(variant, "{'slot':'a b','mode':'TYPE'}", "{'accepted':['dam']}");
            bad(variant, "{'slot':'q1','mode':'TYPE','description':'x'}", "{'accepted':['dam']}"); // chỉ DIAGRAM có description
        }
        ok("SUMMARY", "{'slot':'q1','mode':'BANK'}", "{'option':'w3'}");
        bad("SUMMARY", "{'slot':'q1','mode':'BANK'}", "{'word':'w3'}");
        bad("SUMMARY", "{'slot':'q1','mode':'BANK'}", "{'accepted':['w3']}");
        bad("SUMMARY", "{'slot':'q1','mode':'BANK','options':[{'id':'a','text':'x'},{'id':'b','text':'y'}]}", "{'option':'a'}");
        ok(null, "{'slot':'q1','mode':'SELECT','options':[{'id':'a','text':'x'},{'id':'b','text':'y'}]}", "{'option':'b'}");
        bad(null, "{'slot':'q1','mode':'SELECT','options':[{'id':'a','text':'x'},{'id':'b','text':'y'}]}", "{'option':'z'}");
        bad(null, "{'slot':'q1','mode':'SELECT'}", "{'option':'a'}");
    }

    @Test
    void diagramRequiresDescriptionAndFormDoesNot() {
        ok("DIAGRAM", "{'slot':'p1','mode':'TYPE','description':'Label the valve'}", "{'accepted':['valve']}");
        bad("DIAGRAM", "{'slot':'p1','mode':'TYPE'}", "{'accepted':['valve']}");
        ok("FORM", "{'slot':'p1','mode':'TYPE'}", "{'accepted':['valve']}");
    }
}
