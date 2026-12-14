package com.pps.smartenglish.exercise.grading;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/** Tester PR 5 D-202: OrderGrader so chữ (TextMatch) thay cho so id; các ca biên đổi kết quả so với BuildGrader/LetterOrderGrader cũ. */
class OrderGraderTesterTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private final OrderGrader g = new OrderGrader();

    private static JsonNode j(String s) {
        try {
            return JSON.readTree(s.replace('\'', '"'));
        } catch (Exception e) {
            throw new IllegalArgumentException(e);
        }
    }

    private boolean grade(String payload, String key, String answer) {
        return g.isCorrect(new GradingInput(j(key), Set.of(), j(payload)), j(answer));
    }

    /**
     * Ghi nhận (thấp): ngoài hai khối trùng chữ, các ca sau cũ chấm sai (so id) nay chấm đúng: hai khối chỉ khác hoa thường đổi chỗ, khối
     * chữ khác nhau nhưng ghép ra cùng chuỗi, nhiều khối dấu câu cuối câu đổi chỗ (TextMatch bỏ dấu câu cuối). Đều qua validator cũ.
     */
    @Test
    void textBasedGradingAcceptsMoreThanSwappingIdenticalBlocks() {
        // "It is what it is": đổi "It" và "it"
        String caseOnly = "{'units':[{'id':'b1','text':'It'},{'id':'b2','text':'is'},{'id':'b3','text':'what'},{'id':'b4','text':'it'},{'id':'b5','text':'is'}],'join':'SPACE'}";
        assertTrue(grade(caseOnly, "{'accepted':['It is what it is']}", "{'order':['b4','b2','b3','b1','b5']}"));
        // khối "a" và "a a" khác chữ nhưng ghép ra cùng "a a a"
        String collide = "{'units':[{'id':'b1','text':'a'},{'id':'b2','text':'a a'}],'join':'SPACE'}";
        assertTrue(grade(collide, "{'accepted':['a a a']}", "{'order':['b2','b1']}"));
        // hai khối dấu câu cuối đổi chỗ: "Stop ! ?" và "Stop ? !" cùng chuẩn hóa thành "stop"
        String trailing = "{'units':[{'id':'b1','text':'Stop'},{'id':'b2','text':'!'},{'id':'b3','text':'?'}],'join':'SPACE'}";
        assertTrue(grade(trailing, "{'accepted':['Stop ! ?']}", "{'order':['b1','b3','b2']}"));
        // xếp chữ cái: "hi?!" và "hi!?"
        String letters = "{'units':[{'id':'1','text':'h'},{'id':'2','text':'i'},{'id':'3','text':'?'},{'id':'4','text':'!'}],'join':'NONE'}";
        assertTrue(grade(letters, "{'accepted':['hi?!']}", "{'order':['1','2','4','3']}"));
    }

    /**
     * LỖI (thấp): validator cho 30 khối, mỗi khối tới 500 ký tự, nhưng TextMatch.MAX_CHARS = 2000 làm câu ghép dài hơn luôn sai, kể cả
     * đúng thứ tự. Mong đợi: validator chặn tổng độ dài, hoặc grader chấm được câu đúng.
     */
    @Test
    void longButValidOrderStillGradesCorrect() {
        String units = IntStream.range(0, 30).mapToObj(i -> "{'id':'b" + i + "','text':'" + ("w" + i + " ").repeat(40).strip() + "'}").collect(Collectors.joining(","));
        String accepted = IntStream.range(0, 30).mapToObj(i -> ("w" + i + " ").repeat(40).strip()).collect(Collectors.joining(" "));
        String order = IntStream.range(0, 30).mapToObj(i -> "'b" + i + "'").collect(Collectors.joining(","));
        assertTrue(accepted.length() > TextMatch.MAX_CHARS);
        assertTrue(grade("{'units':[" + units + "],'join':'SPACE'}", "{'accepted':['" + accepted + "']}", "{'order':[" + order + "]}"),
                "câu ghép " + accepted.length() + " ký tự đúng thứ tự vẫn bị chấm sai");
    }

    /** Payload hay câu trả lời lạ không làm grader ném lỗi (500). */
    @Test
    void oddShapesNeverThrow() {
        String p = "{'units':[{'id':'a','text':'x'},{'id':'b','text':'y'}],'join':'SPACE'}";
        for (String answer : List.of("{'order':[null,null]}", "{'order':[{'a':1},[1]]}", "{'order':[1,2]}", "[]", "'a'", "{}", "{'order':{}}")) {
            assertDoesNotThrow(() -> assertFalse(grade(p, "{'accepted':['x y']}", answer)), answer);
        }
        for (String payload : List.of("{'units':[1,2],'join':'SPACE'}", "{'units':'ab'}", "{}", "[]", "{'units':[{'id':'a'},{'text':'y'}]}")) {
            assertDoesNotThrow(() -> assertFalse(grade(payload, "{'accepted':['x y']}", "{'order':['a','b']}")), payload);
        }
        assertDoesNotThrow(() -> assertFalse(grade(p, "{'accepted':'x y'}", "{'order':['a','b']}")));
        // id số và id chuỗi cùng giá trị khớp nhau (JsonValues.scalar)
        assertTrue(grade("{'units':[{'id':1,'text':'x'},{'id':2,'text':'y'}],'join':'SPACE'}", "{'accepted':['x y']}", "{'order':['1',2]}"));
    }
}
