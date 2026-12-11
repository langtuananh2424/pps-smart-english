package com.pps.smartenglish.exercise.grading;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.MissingNode;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/** D-154, D-157: sắp chữ cái và các dạng chọn một giá trị. */
class NewTypeGradersTest {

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

    private static boolean grade(QuestionGrader g, String payload, String key, String answer) {
        return g.isCorrect(in(payload, key), j(answer));
    }

    @Test
    void orderByLettersJoinsWithoutSeparator() {
        var g = new OrderGrader();
        String p = "{'units':[{'id':'a','text':'t'},{'id':'b','text':'C'},{'id':'c','text':'a'}],'join':'NONE'}";
        String k = "{'accepted':['Cat']}";
        assertTrue(grade(g, p, k, "{'order':['b','c','a']}"));
        assertFalse(grade(g, p, k, "{'order':['a','b','c']}"));
        assertFalse(grade(g, p, k, "{'order':['b','c']}")); // thiếu chữ
        assertFalse(grade(g, p, k, "{'order':['b','b','a']}")); // dùng một chữ hai lần
        assertFalse(grade(g, p, k, "{'order':['b','c','zz']}")); // id lạ
        assertFalse(grade(g, p, k, "{'order':'bca'}"));
        assertFalse(g.isCorrect(in(p, k), MissingNode.getInstance()));
    }

    @Test
    void orderByWordsJoinsWithSpacesAndAcceptsSeveralOrders() {
        var g = new OrderGrader();
        String p = "{'units':[{'id':'1','text':'She'},{'id':'2','text':'has been'},{'id':'3','text':'here'}],'join':'SPACE'}";
        String k = "{'accepted':['She has been here','Here she has been']}";
        assertTrue(grade(g, p, k, "{'order':['1','2','3']}"));
        assertTrue(grade(g, p, k, "{'order':['3','1','2']}")); // thứ tự đúng thứ hai
        assertFalse(grade(g, p, k, "{'order':['2','1','3']}"));
        assertFalse(grade(g, p, "{'accepted':[]}", "{'order':['1','2','3']}"));
        assertFalse(g.isCorrect(new GradingInput(null, Set.of(), j(p)), j("{'order':['1','2','3']}")));
    }

    /** Hai khối trùng chữ đổi chỗ vẫn đúng (khác chấm theo id cũ); id sai vẫn sai. */
    @Test
    void orderTreatsUnitsWithTheSameTextAsInterchangeable() {
        var g = new OrderGrader();
        String p = "{'units':[{'id':'x','text':'very'},{'id':'y','text':'very'},{'id':'z','text':'good'}],'join':'SPACE'}";
        String k = "{'accepted':['very very good']}";
        assertTrue(grade(g, p, k, "{'order':['x','y','z']}"));
        assertTrue(grade(g, p, k, "{'order':['y','x','z']}"));
        assertFalse(grade(g, p, k, "{'order':['x','x','z']}"));
    }

    @Test
    void orderRejectsAnOtherwiseCorrectOrderAboveThirtyUnits() {
        var grader = new OrderGrader();
        assertTrue(gradeRepeatedLetters(grader, 30));
        assertFalse(gradeRepeatedLetters(grader, 31));
    }

    private static boolean gradeRepeatedLetters(OrderGrader grader, int count) {
        String letters = IntStream.range(0, count).mapToObj(i -> "{'id':'" + i + "','text':'a'}").collect(Collectors.joining(","));
        String order = IntStream.range(0, count).mapToObj(i -> "'" + i + "'").collect(Collectors.joining(","));
        return grade(grader, "{'units':[" + letters + "],'join':'NONE'}", "{'accepted':['" + "a".repeat(count) + "']}", "{'order':[" + order + "]}");
    }

    @Test
    void matchSingleComparesIdsVerbatim() {
        var g = new MatchGrader();
        String payload = "{'item':'Paragraph B'}";
        assertTrue(grade(g, payload, "{'option':'iv'}", "{'value':'iv'}"), g.type().name());
        assertFalse(grade(g, payload, "{'option':'iv'}", "{'value':' IV '}")); // D-202: id so nguyên văn
        assertFalse(grade(g, payload, "{'option':'iv'}", "{'value':'v'}"));
        assertFalse(grade(g, payload, "{'option':'iv'}", "{'option':'iv'}")); // trường đáp án cũ
        assertFalse(grade(g, payload, "{'option':'iv'}", "{'value':4}"));
        assertFalse(g.isCorrect(new GradingInput(j("{'option':'iv'}"), Set.of(), j(payload)), MissingNode.getInstance()));
    }
}
