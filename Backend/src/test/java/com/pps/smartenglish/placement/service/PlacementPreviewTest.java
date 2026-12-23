package com.pps.smartenglish.placement.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.pps.smartenglish.exercise.domain.QuestionBank;
import com.pps.smartenglish.exercise.dto.QuestionBankSkillCount;
import com.pps.smartenglish.placement.dto.PlacementDtos.TestSummary;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class PlacementPreviewTest {

    @Test
    void sumsCountsAndPreservesTimeInSeconds() {
        var counts = List.of(new QuestionBankSkillCount(null, "LISTENING", 7), new QuestionBankSkillCount(null, "GRAMMAR", 2));

        assertEquals(new TestSummary(null, "IELTS", "Test", 9, 1865, Map.of("LISTENING", 7L, "GRAMMAR", 2L)),
                PlacementStartService.summarize(QuestionBank.placement("Test", 1865, QuestionBank.IELTS), counts));
    }

    @Test
    void emptyCountsProduceAnEmptySkillMap() {
        assertEquals(new TestSummary(null, "CEFR", "Test", 0, 1800, Map.of()), PlacementStartService.summarize(QuestionBank.placement("Test", 1800, QuestionBank.CEFR), List.of()));
    }

    /** #55 (a): câu không có kỹ năng (dữ liệu cũ) không được làm xem trước ném NPE; vẫn tính vào tổng số câu. */
    @Test
    void questionWithoutSkillDoesNotBreakSummary() {
        var counts = new java.util.ArrayList<QuestionBankSkillCount>();
        counts.add(new QuestionBankSkillCount(null, "READING", 3));
        counts.add(new QuestionBankSkillCount(null, null, 1));

        assertEquals(4, PlacementStartService.summarize(QuestionBank.placement("Test", 1800, QuestionBank.IELTS), counts).questionCount());
    }
}
