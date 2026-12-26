package com.pps.smartenglish.exercise.validation;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pps.smartenglish.shared.error.ApiException;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/** D-154, D-157: mỗi kiểu mới một validator; hợp lệ và không hợp lệ. */
class NewTypeValidatorsTest {

    private static final ObjectMapper JSON = new ObjectMapper();

    private static JsonNode j(String s) {
        try {
            return s == null ? null : JSON.readTree(s.replace('\'', '"'));
        } catch (Exception e) {
            throw new IllegalArgumentException(e);
        }
    }

    private static void ok(QuestionValidator v, String payload, String key) {
        assertDoesNotThrow(() -> v.validate(new QuestionDraft(j(payload), j(key), List.of()), Set.of()));
    }

    private static void bad(QuestionValidator v, String payload, String key) {
        assertThrows(ApiException.class, () -> v.validate(new QuestionDraft(j(payload), j(key), List.of()), Set.of()));
    }

    @Test
    void orderByLetters() {
        var v = new OrderValidator();
        String p = "{'units':[{'id':'1','text':'c'},{'id':'2','text':'A'},{'id':'3','text':'t'}],'join':'NONE'}";
        ok(v, p, "{'accepted':['cat']}");
        ok(v, p, "{'accepted':['TAC','cat']}"); // không phân biệt hoa thường, thứ tự tùy ý
        bad(v, p, "{'accepted':['cab']}"); // chữ lạ
        bad(v, p, "{'accepted':['ca']}"); // thiếu chữ
        bad(v, p, "{'accepted':[]}");
        bad(v, p, "{'accepted':['cat'],'word':'cat'}"); // trường lạ
        bad(v, "{'units':[{'id':'1','text':'c'}],'join':'NONE'}", "{'accepted':['c']}"); // dưới 2 khối
        bad(v, "{'units':[{'id':'1','text':'c'},{'id':'1','text':'a'}],'join':'NONE'}", "{'accepted':['ca']}"); // id lặp
        bad(v, "{'units':[{'id':'1','text':'ca'},{'id':'2','text':'t'}],'join':'NONE'}", "{'accepted':['cat']}"); // khối dài hơn một ký tự
        bad(v, p.replace("NONE", "OTHER"), "{'accepted':['cat']}");
        bad(v, p.replace(",'join':'NONE'", ""), "{'accepted':['cat']}"); // thiếu join
        bad(v, null, "{'accepted':['cat']}");
    }

    @Test
    void orderByWordsChecksTheWordMultiset() {
        var v = new OrderValidator();
        String p = "{'units':[{'id':'1','text':'She'},{'id':'2','text':'has been'},{'id':'3','text':'here.'}],'join':'SPACE'}";
        ok(v, p, "{'accepted':['She has been here.']}");
        ok(v, p, "{'accepted':['She has been here','Here. she has been']}");
        bad(v, p, "{'accepted':['Here she has been']}"); // dấu chấm của khối "here." giữa câu không bị bỏ nên không thứ tự nào ra chuỗi này
        bad(v, p, "{'accepted':['She has here']}"); // thiếu từ
        bad(v, p, "{'accepted':['She has been here','She was here']}"); // một chuỗi không ghép được
        bad(v, p, "{'accepted':['" + "a".repeat(5) + "']}");
        bad(v, p, "{'accepted':" + "['She has been here','She has been here','She has been here','She has been here','She has been here',"
                + "'She has been here','She has been here','She has been here','She has been here','She has been here','She has been here']}"); // trên 10 chuỗi
    }

    @Test
    void orderRejectsThirtyOneUnits() {
        var v = new OrderValidator();
        ok(v, repeatedLetters(30), "{'accepted':['" + "a".repeat(30) + "']}");
        bad(v, repeatedLetters(31), "{'accepted':['" + "a".repeat(31) + "']}");
    }

    private static String repeatedLetters(int count) {
        String letters = IntStream.range(0, count).mapToObj(i -> "{'id':'" + i + "','text':'a'}").collect(Collectors.joining(","));
        return "{'units':[" + letters + "],'join':'NONE'}";
    }

    @Test
    void pickInTextSelectAndScoring() {
        var v = new PickFixValidators.PickInText();
        String p = "{'tokens':['She','has','been','here']}";
        var codes = Set.of("PASSIVE");
        assertDoesNotThrow(() -> v.validate(new QuestionDraft(j(p), j("{'spans':[{'start':1,'end':2,'element':'PASSIVE'}]}"), List.of()), codes));
        String word = "{'tokens':['She','has','been','here'],'select':'WORD','scoring':'ALL'}";
        assertDoesNotThrow(() -> v.validate(new QuestionDraft(j(word), j("{'spans':[{'start':1,'end':1,'element':'PASSIVE'}]}"), List.of()), codes));
        assertThrows(ApiException.class, () -> v.validate(new QuestionDraft(j(word), j("{'spans':[{'start':1,'end':2,'element':'PASSIVE'}]}"), List.of()), codes)); // WORD: một token
        assertThrows(ApiException.class, () -> v.validate(new QuestionDraft(j("{'tokens':['a'],'select':'LINE'}"),
                j("{'spans':[{'start':0,'end':0,'element':'PASSIVE'}]}"), List.of()), codes));
        assertThrows(ApiException.class, () -> v.validate(new QuestionDraft(j("{'tokens':['a'],'scoring':'HALF'}"),
                j("{'spans':[{'start':0,'end':0,'element':'PASSIVE'}]}"), List.of()), codes));
    }

    @Test
    void rewriteNeedsAWordOrAnElement() {
        var v = new RewriteValidator();
        var codes = Set.of("PASSIVE");
        assertDoesNotThrow(() -> v.validate(new QuestionDraft(j("{'sentence':'s','requiredWord':'although'}"), null, List.of()), codes));
        assertDoesNotThrow(() -> v.validate(new QuestionDraft(j("{'sentence':'s','requiredElement':'PASSIVE'}"), j("{}"), List.of()), codes));
        assertDoesNotThrow(() -> v.validate(new QuestionDraft(j("{'sentence':'s','requiredWord':'w','requiredElement':'PASSIVE'}"), j("{'accepted':['x']}"), List.of()), codes));
        assertThrows(ApiException.class, () -> v.validate(new QuestionDraft(j("{'sentence':'s'}"), null, List.of()), codes));
        assertThrows(ApiException.class, () -> v.validate(new QuestionDraft(j("{'sentence':'s','requiredElement':'NOPE'}"), null, List.of()), codes));
        assertThrows(ApiException.class, () -> v.validate(new QuestionDraft(j("{'sentence':'s','requiredWord':'w'}"), j("{'acceptedAnswers':['x']}"), List.of()), codes));
    }

    @Test
    void matchSingleWithEveryVariant() {
        var v = new MatchValidator();
        String p = "{'item':'text'}";
        ok(v, p, "{'option':'B'}");
        bad(v, p, "{'option':''}");
        bad(v, p, "{'word':'B'}"); // sai tên trường đáp án
        bad(v, "{'other':'text'}", "{'option':'B'}");
        bad(v, "{'item':'text','statement':'x'}", "{'option':'B'}");
        for (var variant : com.pps.smartenglish.exercise.domain.MatchVariant.values()) {
            assertDoesNotThrow(() -> v.validate(new QuestionDraft(j(p), j("{'option':'B'}"), List.of(), variant.name(), List.of()), Set.of()), variant.name());
        }
        assertThrows(ApiException.class, () -> v.validate(new QuestionDraft(j(p), j("{'option':'B'}"), List.of(), "SENTENCE", List.of()), Set.of()));
        // biến thể chỉ có ở Cách B: câu Cách A có biến thể bị từ chối
        String a = "{'items':[{'id':'1','text':'x'}],'options':[{'id':'A','text':'a'},{'id':'B','text':'b'}]}";
        assertThrows(ApiException.class, () -> v.validate(new QuestionDraft(j(a), j("{'matches':{'1':'A'}}"), List.of(), "MAP", List.of()), Set.of()));
    }
}
