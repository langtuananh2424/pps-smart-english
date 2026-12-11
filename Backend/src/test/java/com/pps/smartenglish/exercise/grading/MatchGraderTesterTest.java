package com.pps.smartenglish.exercise.grading;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pps.smartenglish.exercise.domain.QuestionType;
import java.math.BigDecimal;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Tester D-202: MatchGrader qua GraderRegistry (đường chấm thật) với PARTIAL/ALL, câu trả lời sai hình dạng, reuse và id nguyên văn. */
class MatchGraderTesterTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private final GraderRegistry registry = new GraderRegistry(List.of(new MatchGrader()));

    private static JsonNode j(String s) {
        try {
            return s == null ? null : JSON.readTree(s);
        } catch (Exception e) {
            throw new IllegalArgumentException(e);
        }
    }

    private BigDecimal credit(String payload, String key, String answer) {
        return registry.credit(QuestionType.MATCH, new GradingInput(j(key), Set.of(), j(payload), null), j(answer));
    }

    private static void eq(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual.setScale(2, java.math.RoundingMode.HALF_UP)), "credit " + actual);
    }

    private static final String P = "{\"items\":[{\"id\":\"i1\",\"text\":\"x\"},{\"id\":\"i2\",\"text\":\"y\"},{\"id\":\"i3\",\"text\":\"z\"}],"
            + "\"options\":[{\"id\":\"A\",\"text\":\"a\"},{\"id\":\"B\",\"text\":\"b\"}]%s}";
    private static final String K = "{\"matches\":{\"i1\":\"A\",\"i2\":\"B\",\"i3\":\"A\"}}"; // key lặp A: reuse không ảnh hưởng chấm

    @Test
    void partialIsDefaultAndUnansweredItemsCountWrong() {
        eq("1.00", credit(P.formatted(""), K, "{\"matches\":{\"i1\":\"A\",\"i2\":\"B\",\"i3\":\"A\"}}"));
        eq("0.67", credit(P.formatted(""), K, "{\"matches\":{\"i1\":\"A\",\"i2\":\"B\"}}"));
        eq("0.33", credit(P.formatted(""), K, "{\"matches\":{\"i1\":\"A\",\"i2\":\"A\",\"i3\":\"B\"}}"));
        eq("0.67", credit(P.formatted(",\"scoring\":\"PARTIAL\""), K, "{\"matches\":{\"i1\":\"A\",\"i2\":\"B\",\"i3\":\"B\"}}"));
        eq("0.00", credit(P.formatted(",\"reuse\":true"), K, "{\"matches\":{\"i1\":\"a\",\"i2\":\"b\",\"i3\":\"a\"}}")); // id so nguyên văn
    }

    @Test
    void allGivesCreditOnlyWhenEveryItemMatches() {
        eq("1.00", credit(P.formatted(",\"scoring\":\"ALL\""), K, "{\"matches\":{\"i1\":\"A\",\"i2\":\"B\",\"i3\":\"A\"}}"));
        eq("0.00", credit(P.formatted(",\"scoring\":\"ALL\""), K, "{\"matches\":{\"i1\":\"A\",\"i2\":\"B\"}}"));
        eq("0.00", credit(P.formatted(",\"scoring\":\"ALL\""), K, "{\"matches\":{\"i1\":\"A\",\"i2\":\"B\",\"i3\":\"A\",\"x\":\"A\"}}"));
    }

    @Test
    void malformedAnswersScoreZeroWithoutThrowing() {
        for (String bad : new String[] {null, "null", "\"A\"", "5", "[]", "{}", "{\"matches\":null}", "{\"matches\":\"A\"}", "{\"matches\":[\"A\",\"B\",\"A\"]}",
                "{\"matches\":{\"i1\":{\"id\":\"A\"},\"i2\":[\"B\"],\"i3\":null}}", "{\"pairs\":{\"i1\":\"A\",\"i2\":\"B\",\"i3\":\"A\"}}", "{\"value\":\"A\"}"}) {
            eq("0.00", credit(P.formatted(""), K, bad));
            eq("0.00", credit(P.formatted(",\"scoring\":\"ALL\""), K, bad));
        }
        // dữ liệu hỏng phía đề cũng không gây lỗi 500
        eq("0.00", credit(null, null, "{\"matches\":{\"i1\":\"A\"}}"));
        eq("0.00", credit(P.formatted(""), "{\"matches\":[]}", "{\"matches\":{\"i1\":\"A\"}}"));
        eq("0.00", credit(P.formatted(""), "{}", "{\"matches\":{}}"));
        eq("0.00", credit("{\"item\":\"x\"}", null, "{\"value\":\"A\"}"));
    }

    @Test
    void wayBComparesValueWithKeyOptionVerbatim() {
        String p = "{\"item\":\"Paragraph B\"}";
        eq("1.00", credit(p, "{\"option\":\"ii\"}", "{\"value\":\"ii\"}"));
        eq("0.00", credit(p, "{\"option\":\"ii\"}", "{\"value\":\"II\"}"));
        eq("0.00", credit(p, "{\"option\":\"ii\"}", "{\"value\":\" ii\"}"));
        eq("0.00", credit(p, "{\"option\":\"ii\"}", "{\"value\":[\"ii\"]}"));
        eq("0.00", credit(p, "{\"option\":\"ii\"}", "{\"matches\":{\"i1\":\"ii\"}}"));
        // client web cũ (trước D-202) gửi {option}; sau V71 câu này không còn được chấm đúng
        eq("0.00", credit(p, "{\"option\":\"ii\"}", "{\"option\":\"ii\"}"));
        // payload Cách B đi kèm scoring lạ cũng chỉ chấm cả câu
        eq("1.00", credit("{\"item\":\"x\",\"scoring\":\"PARTIAL\"}", "{\"option\":\"A\"}", "{\"value\":\"A\"}"));
    }

    @Test
    void correctAnswerIsTheStoredKey() {
        var input = new GradingInput(j(K), Set.of(), j(P.formatted("")), null);
        assertEquals(j(K), registry.correctAnswer(QuestionType.MATCH, input));
        assertTrue(registry.isAutoGraded(QuestionType.MATCH));
        assertFalse(registry.isAutoGraded(QuestionType.CHOICE_ONE)); // chỉ đăng ký MatchGrader trong test này
    }
}
