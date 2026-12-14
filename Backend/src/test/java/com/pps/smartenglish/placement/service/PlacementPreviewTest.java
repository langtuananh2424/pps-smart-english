package com.pps.smartenglish.placement.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.pps.smartenglish.exercise.dto.QuestionSkillCount;
import com.pps.smartenglish.placement.dto.PlacementDtos.Preview;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class PlacementPreviewTest {

    @Test
    void sumsCountsAndPreservesTimeInSeconds() {
        var counts = List.of(new QuestionSkillCount("LISTENING", 7), new QuestionSkillCount("GRAMMAR", 2));

        assertEquals(new Preview(9, 1865, Map.of("LISTENING", 7L, "GRAMMAR", 2L)),
                PlacementStartService.summarize(1865, counts));
    }

    @Test
    void emptyCountsProduceAnEmptySkillMap() {
        assertEquals(new Preview(0, 1800, Map.of()), PlacementStartService.summarize(1800, List.of()));
    }

    /** #55 (a): câu không có kỹ năng (dữ liệu cũ) không được làm xem trước ném NPE; vẫn tính vào tổng số câu. */
    @Test
    void questionWithoutSkillDoesNotBreakSummary() {
        var counts = new java.util.ArrayList<QuestionSkillCount>();
        counts.add(new QuestionSkillCount("READING", 3));
        counts.add(new QuestionSkillCount(null, 1));

        assertEquals(4, PlacementStartService.summarize(1800, counts).questionCount());
    }
}
