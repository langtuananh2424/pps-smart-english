package com.pps.smartenglish.catalog.steps;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pps.smartenglish.catalog.api.AnswerTextMatcher;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** FR-LMS-05: nội dung bắt buộc của từng loại bước và cách chấm từng kiểu câu. */
class StepRulesTest {

    private final ObjectMapper json = new ObjectMapper();
    private final StepStrategies strategies = new StepStrategies();
    private final AnswerTextMatcher matcher = (given, accepted) -> {
        for (String a : accepted) {
            if (a.equalsIgnoreCase(given.strip())) {
                return true;
            }
        }
        return false;
    };

    private StepContent content(String raw) throws Exception {
        return json.readValue(raw.replace('\'', '"'), StepContent.class);
    }

    private static final String OPTIONS = "'options':[{'id':'a','text':'I'},{'id':'b','text':'am'}]";

    private static String q(String id, String kind, String answer, String extra) {
        return "{'id':'" + id + "','kind':'" + kind + "','prompt':'p','answer':" + answer + (extra.isEmpty() ? "" : "," + extra) + "}";
    }

    @Test
    void everyTypeAcceptsItsContentAndRejectsAnEmptyStep() throws Exception {
        var samples = Map.of(
                StepType.SCENARIO, "{'lines':[{'text':'Hi'}],'questions':[" + q("c", "CHOICE_ONE", "'a'", OPTIONS) + "]}",
                StepType.PATTERN_HUNT, "{'tokens':[{'id':'t','text':'goes'}],'questions':[" + q("s", "SELECT_TOKENS", "['t']", "") + "]}",
                StepType.GROUP_SORT, "{'groups':[{'id':'x','text':'A'},{'id':'y','text':'B'}],'questions':[" + q("g", "GROUP_SORT", "'x'", "") + "]}",
                StepType.RULE, "{'table':[[{'text':'He'},{'questionId':'r'}]],'questions':[" + q("r", "FILL_BLANK", "['goes']", "") + "]}",
                StepType.ERROR_CORRECTION, "{'questions':[" + q("e", "ERROR_CORRECTION", "{'token':'a','replacements':['am']}", OPTIONS) + "]}",
                StepType.QUICK_PRACTICE, "{'questions':[" + q("o", "ORDERING", "['a','b']", OPTIONS) + "]}",
                StepType.REAL_USE, "{'questions':[" + q("p", "PERSONAL", "null", "") + "]}",
                StepType.RECAP, "{'cards':['Nhớ']}",
                StepType.BILINGUAL_READING, "{'lines':[{'text':'Cat','translation':'Mèo'}]}");
        assertEquals(StepType.values().length, samples.size());
        for (var sample : samples.entrySet()) {
            assertTrue(strategies.complete(sample.getKey(), content(sample.getValue())), sample.getKey().name());
            assertFalse(strategies.complete(sample.getKey(), content("{}")), sample.getKey().name());
        }
    }

    @Test
    void gradesEveryAutoKind() throws Exception {
        var c = content("{'questions':[" + q("s", "SELECT_TOKENS", "['a','b']", "") + ","
                + q("o", "ORDERING", "['a','b']", OPTIONS) + ","
                + q("e", "ERROR_CORRECTION", "{'token':'a','replacements':['am']}", OPTIONS) + "]}");
        var select = c.questions().get(0);
        var order = c.questions().get(1);
        var fix = c.questions().get(2);
        assertTrue(StepAnswers.correct(select, json.readTree("[\"b\",\"a\"]"), matcher));
        assertFalse(StepAnswers.correct(select, json.readTree("[\"a\"]"), matcher));
        assertTrue(StepAnswers.correct(order, json.readTree("[\"a\",\"b\"]"), matcher));
        assertFalse(StepAnswers.correct(order, json.readTree("[\"b\",\"a\"]"), matcher));
        assertTrue(StepAnswers.correct(fix, json.readTree("{\"token\":\"a\",\"replacement\":\"AM\"}"), matcher));
        assertFalse(StepAnswers.correct(fix, json.readTree("{\"token\":\"b\",\"replacement\":\"am\"}"), matcher));
    }
}
