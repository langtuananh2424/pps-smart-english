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
    void letterOrder() {
        var g = new LetterOrderGrader();
        String p = "{'letters':[{'id':'a','ch':'t'},{'id':'b','ch':'C'},{'id':'c','ch':'a'}]}";
        String k = "{'word':'Cat'}";
        assertTrue(grade(g, p, k, "{'order':['b','c','a']}"));
        assertFalse(grade(g, p, k, "{'order':['a','b','c']}"));
        assertFalse(grade(g, p, k, "{'order':['b','c']}")); // thiếu chữ
        assertFalse(grade(g, p, k, "{'order':['b','b','a']}")); // dùng một chữ hai lần
        assertFalse(grade(g, p, k, "{'order':['b','c','zz']}")); // id lạ
        assertFalse(grade(g, p, k, "{'order':'bca'}"));
        assertFalse(g.isCorrect(in(p, k), MissingNode.getInstance()));
    }

    @Test
    void letterOrderRejectsAnOtherwiseCorrectOrderAboveThirtyLetters() {
        var grader = new LetterOrderGrader();
        assertTrue(gradeRepeatedLetters(grader, 30));
        assertFalse(gradeRepeatedLetters(grader, 31));
    }

    private static boolean gradeRepeatedLetters(LetterOrderGrader grader, int count) {
        String letters = IntStream.range(0, count).mapToObj(i -> "{'id':'" + i + "','ch':'a'}").collect(Collectors.joining(","));
        String order = IntStream.range(0, count).mapToObj(i -> "'" + i + "'").collect(Collectors.joining(","));
        return grade(grader, "{'letters':[" + letters + "]}", "{'word':'" + "a".repeat(count) + "'}", "{'order':[" + order + "]}");
    }

    @Test
    void pickTypes() {
        QuestionGrader[] options = {new NewTypeGraders.MatchInfo(), new NewTypeGraders.MatchHeadings(), new NewTypeGraders.MatchFeatures(),
                new NewTypeGraders.MatchEndings(), new NewTypeGraders.Matching(), new NewTypeGraders.MapLabel()};
        for (var g : options) {
            assertTrue(grade(g, null, "{'option':'iv'}", "{'option':' IV '}"), g.type().name());
            assertFalse(grade(g, null, "{'option':'iv'}", "{'option':'v'}"));
            assertFalse(grade(g, null, "{'option':'iv'}", "{'word':'iv'}"));
            assertFalse(grade(g, null, "{'option':'iv'}", "{'option':4}"));
            assertFalse(g.isCorrect(in(null, "{'option':'iv'}"), MissingNode.getInstance()));
        }
    }
}
