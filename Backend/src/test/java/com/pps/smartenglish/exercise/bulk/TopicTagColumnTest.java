package com.pps.smartenglish.exercise.bulk;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.pps.smartenglish.exercise.domain.TopicTag;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Tester D-202: cột "Thẻ chủ đề" của file nhập báo lỗi đúng cột với giá trị lạ, gộp với thẻ suy từ sheet cũ. */
class TopicTagColumnTest {

    private final TemplateRegistry registry = new TemplateRegistry(List.of(
            new ChoiceTemplates.Mcq(), new NewTypeTemplates.Multi(), new NewTypeTemplates.TrueFalse()));

    private static RowCells row(String tags) {
        return row(tags, null);
    }

    private static RowCells row(String tags, TopicTag legacy) {
        var cells = new RowCells(null, legacy).put("Đề", "Choose a word.").put("Lựa chọn A", "And").put("Lựa chọn B", "But")
                .put("Đáp án đúng", "B");
        return tags == null ? cells : cells.put("Thẻ chủ đề", tags);
    }

    private ImportTemplate one() {
        return registry.resolveCode("CHOICE_ONE").orElseThrow().template();
    }

    @Test
    void unknownTopicTagIsARowErrorOnTheTagColumn() {
        for (String bad : List.of("Từ vựng", "CONNECTIVE_MCQ", "Từ nối, Phát âm", "x")) {
            var e = assertThrows(RowException.class, () -> one().toRequest(row(bad)), bad);
            assertEquals("Thẻ chủ đề", e.field(), bad);
        }
    }

    @Test
    void codesLabelsAndSeparatorsAreAccepted() {
        assertEquals(List.of("GRAMMAR"), one().toRequest(row("grammar")).topicTags());
        assertEquals(List.of("CONNECTIVE", "GRAMMAR"), one().toRequest(row(" Từ nối ; NGỮ PHÁP ")).topicTags());
        assertEquals(List.of("CONNECTIVE", "GRAMMAR"), one().toRequest(row("Từ nối, connective; Ngữ pháp, GRAMMAR")).topicTags());
        assertEquals(List.of(), one().toRequest(row(null)).topicTags());
        assertEquals(List.of(), one().toRequest(row(" , ; ")).topicTags());
    }

    @Test
    void legacyConnectiveSheetMergesWithTheColumnWithoutDuplicates() {
        assertEquals(List.of("GRAMMAR", "CONNECTIVE"), one().toRequest(row("Ngữ pháp", TopicTag.CONNECTIVE)).topicTags());
        assertEquals(List.of("CONNECTIVE"), one().toRequest(row("Từ nối", TopicTag.CONNECTIVE)).topicTags());
    }
}
