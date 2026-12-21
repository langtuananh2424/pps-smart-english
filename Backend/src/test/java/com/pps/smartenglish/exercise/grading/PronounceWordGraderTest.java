package com.pps.smartenglish.exercise.grading;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.MissingNode;
import com.pps.smartenglish.exercise.domain.QuestionType;
import com.pps.smartenglish.pronunciation.config.PronunciationProperties;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** D-240: máy chủ quyết đúng/sai câu Đọc to từ theo ngưỡng cấu hình và chỉ nhận kết quả khớp chuỗi âm của câu. */
class PronounceWordGraderTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private final PronounceWordGrader grader = new PronounceWordGrader(new PronunciationProperties(1, 30, 80));
    private final GradingInput cat = new GradingInput(null, Set.of(), j("{\"word\":\"cat\",\"phones\":\"K AE T\"}"));

    private static JsonNode j(String s) {
        try {
            return JSON.readTree(s);
        } catch (Exception e) {
            throw new IllegalArgumentException(e);
        }
    }

    private static JsonNode answer(int score, int... phoneScores) {
        String[] names = {"K", "AE", "T"};
        var phones = JSON.createArrayNode();
        for (int i = 0; i < phoneScores.length; i++) {
            phones.addObject().put("phone", names[i % 3]).put("score", phoneScores[i]).putNull("heardAs");
        }
        var a = JSON.createObjectNode().put("score", score);
        a.set("phones", phones);
        return a;
    }

    @Test
    void passesFromTheConfiguredThreshold() {
        assertEquals(QuestionType.PRONOUNCE_WORD, grader.type());
        assertTrue(grader.isCorrect(cat, answer(80, 80, 79, 81)));
        assertTrue(grader.isCorrect(cat, answer(100, 100, 100, 100)));
        assertFalse(grader.isCorrect(cat, answer(79, 80, 78, 79)));
        assertEquals(0, Credit.ONE.compareTo(grader.credit(cat, answer(90, 90, 90, 90))));
        assertEquals(0, Credit.ZERO.compareTo(grader.credit(cat, answer(50, 50, 50, 50))));
    }

    @Test
    void anotherThresholdComesFromConfiguration() {
        var lenient = new PronounceWordGrader(new PronunciationProperties(1, 30, 60));
        assertTrue(lenient.isCorrect(cat, answer(65, 65, 65, 65)));
        assertFalse(grader.isCorrect(cat, answer(65, 65, 65, 65)));
    }

    @Test
    void rejectsResultsThatDoNotMatchTheQuestionPhones() {
        assertFalse(grader.isCorrect(cat, answer(90, 90, 90)), "thiếu âm");
        assertFalse(grader.isCorrect(cat, answer(90, 90, 90, 90, 90)), "thừa âm");
        var wrongOrder = j("{\"score\":90,\"phones\":[{\"phone\":\"AE\",\"score\":90},{\"phone\":\"K\",\"score\":90},{\"phone\":\"T\",\"score\":90}]}");
        assertFalse(grader.isCorrect(cat, wrongOrder));
        var otherWord = new GradingInput(null, Set.of(), j("{\"word\":\"dog\",\"phones\":\"D AO G\"}"));
        assertFalse(grader.isCorrect(otherWord, answer(90, 90, 90, 90)));
    }

    @Test
    void rejectsAWordScoreThatIsNotTheMeanOfItsPhones() {
        assertFalse(grader.isCorrect(cat, answer(100, 10, 10, 10)), "chỉ sửa điểm cả từ");
        assertTrue(grader.isCorrect(cat, answer(81, 80, 80, 81)), "làm tròn lệch tối đa 1");
    }

    @Test
    void malformedAnswersAreWrongNotErrors() {
        for (String bad : List.of("{}", "{\"score\":\"90\"}", "{\"score\":90.5,\"phones\":[]}", "{\"score\":101}", "{\"score\":-1}",
                "{\"score\":90,\"phones\":\"K AE T\"}",
                "{\"score\":90,\"phones\":[{\"phone\":\"K\",\"score\":90},{\"phone\":\"AE\",\"score\":90},{\"phone\":\"T\",\"score\":190}]}",
                "{\"score\":90,\"phones\":[{\"phone\":\"K\",\"score\":90,\"heardAs\":\"XX\"},{\"phone\":\"AE\",\"score\":90},{\"phone\":\"T\",\"score\":90}]}")) {
            assertFalse(grader.isCorrect(cat, j(bad)), bad);
        }
        assertFalse(grader.isCorrect(cat, MissingNode.getInstance()));
        assertFalse(grader.isCorrect(new GradingInput(null, Set.of(), null), answer(90, 90, 90, 90)), "câu thiếu chuỗi âm");
        var heard = j("{\"score\":90,\"phones\":[{\"phone\":\"K\",\"score\":90,\"heardAs\":\"G\"},{\"phone\":\"AE\",\"score\":90},{\"phone\":\"T\",\"score\":90}]}");
        assertTrue(grader.isCorrect(cat, heard));
    }

    @Test
    void correctAnswerShowsTheTargetPhones() {
        assertEquals("K AE T", grader.correctAnswer(cat).get("phones").asText());
        assertTrue(grader.correctAnswer(cat).path("stressedPhones").isMissingNode());
        var stressed = new GradingInput(null, Set.of(), j("{\"word\":\"cat\",\"phones\":\"K AE T\",\"stressedPhones\":\"K AE1 T\"}"));
        assertEquals("K AE1 T", grader.correctAnswer(stressed).get("stressedPhones").asText());
        assertNull(grader.correctAnswer(new GradingInput(null, Set.of(), null)));
    }
}
