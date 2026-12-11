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
    void letterOrder() {
        var v = new LetterOrderValidator();
        String p = "{'letters':[{'id':'1','ch':'c'},{'id':'2','ch':'A'},{'id':'3','ch':'t'}]}";
        ok(v, p, "{'word':'cat'}");
        ok(v, p, "{'word':'TAC'}"); // không phân biệt hoa thường, thứ tự tùy ý
        bad(v, p, "{'word':'cab'}"); // chữ lạ
        bad(v, p, "{'word':'ca'}"); // thiếu chữ
        bad(v, "{'letters':[{'id':'1','ch':'c'}]}", "{'word':'c'}"); // dưới 2 chữ
        bad(v, "{'letters':[{'id':'1','ch':'c'},{'id':'1','ch':'a'}]}", "{'word':'ca'}"); // id lặp
        bad(v, "{'letters':[{'id':'1','ch':'ca'},{'id':'2','ch':'t'}]}", "{'word':'cat'}"); // ch dài hơn một ký tự
        bad(v, null, "{'word':'cat'}");
    }

    @Test
    void letterOrderRejectsThirtyOneLetters() {
        var v = new LetterOrderValidator();
        ok(v, repeatedLetters(30), "{'word':'" + "a".repeat(30) + "'}");
        bad(v, repeatedLetters(31), "{'word':'" + "a".repeat(31) + "'}");
    }

    private static String repeatedLetters(int count) {
        String letters = IntStream.range(0, count).mapToObj(i -> "{'id':'" + i + "','ch':'a'}").collect(Collectors.joining(","));
        return "{'letters':[" + letters + "]}";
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
