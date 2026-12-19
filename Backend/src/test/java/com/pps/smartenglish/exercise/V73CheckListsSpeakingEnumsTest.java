package com.pps.smartenglish.exercise;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.pps.smartenglish.exercise.domain.GapFillVariant;
import com.pps.smartenglish.exercise.domain.MatchVariant;
import com.pps.smartenglish.exercise.domain.QuestionType;
import com.pps.smartenglish.exercise.domain.SpeakingVariant;
import com.pps.smartenglish.exercise.domain.TopicTag;
import com.pps.smartenglish.exercise.domain.TrueFalseVariant;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/**
 * Tester D-202: CHECK của V73 phải khớp đúng enum Java, không cần Docker. Thiếu một kiểu thì insert câu kiểu đó hỏng (500),
 * thừa kiểu cũ thì CHECK không chặn được dữ liệu kiểu đã bỏ.
 */
class V73CheckListsSpeakingEnumsTest {

    private static String sql(String file) throws IOException {
        try (InputStream in = V73CheckListsSpeakingEnumsTest.class.getResourceAsStream("/db/migration/" + file)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static Set<String> quoted(String sql, String constraint, String terminator) {
        int start = sql.indexOf(constraint);
        assertTrue(start >= 0, "Không thấy " + constraint);
        int end = sql.indexOf(terminator, start);
        Matcher m = Pattern.compile("'([A-Z_]+)'").matcher(sql.substring(start, end));
        Set<String> out = new TreeSet<>();
        while (m.find()) {
            out.add(m.group(1));
        }
        return out;
    }

    private static Set<String> names(Enum<?>[] values) {
        return Arrays.stream(values).map(Enum::name).collect(Collectors.toCollection(TreeSet::new));
    }

    /** CHECK mới nhất của questions.type: V86 thêm PRONOUNCE_WORD (D-240). */
    @Test
    void typeCheckListsExactlyTheJavaQuestionTypes() throws IOException {
        assertEquals(names(QuestionType.values()), quoted(sql("V86__question_pronounce_word.sql"), "ck_questions_type_v13", ";"));
    }

    @Test
    void variantCheckListsExactlyTheTrueFalseGapFillMatchAndSpeakingVariants() throws IOException {
        Set<String> expected = names(TrueFalseVariant.values());
        expected.addAll(names(GapFillVariant.values()));
        expected.addAll(names(MatchVariant.values()));
        expected.addAll(names(SpeakingVariant.values()));
        assertEquals(expected, quoted(sql("V73__question_speaking.sql"), "ADD CONSTRAINT ck_questions_variant", "))"));
    }

    @Test
    void topicTagCheckListsExactlyTheTopicTags() throws IOException {
        assertEquals(names(TopicTag.values()), quoted(sql("V69__question_choice_types.sql"), "ck_questions_topic_tags", "),"));
    }
}
