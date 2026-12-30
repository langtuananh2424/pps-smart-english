package com.pps.smartenglish.placement.service;

import static com.pps.smartenglish.placement.domain.CefrLevel.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.pps.smartenglish.catalog.api.CourseOutlineReader;
import com.pps.smartenglish.catalog.api.CourseOutlineReader.CourseSummary;
import com.pps.smartenglish.placement.domain.CefrLevel;
import com.pps.smartenglish.placement.domain.PlacementAttempt;
import com.pps.smartenglish.placement.domain.PlacementLevelCourse;
import com.pps.smartenglish.placement.domain.PlacementLevelRule;
import com.pps.smartenglish.placement.repository.PlacementLevelCourseRepository;
import com.pps.smartenglish.placement.repository.PlacementLevelRuleRepository;
import com.pps.smartenglish.shared.error.ApiException;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class CefrScaleTest {
    private final PlacementLevelRuleRepository rules = mock(PlacementLevelRuleRepository.class);
    private final PlacementLevelCourseRepository mappings = mock(PlacementLevelCourseRepository.class);
    private final CourseOutlineReader courses = mock(CourseOutlineReader.class);
    private final CefrScale scale = new CefrScale(rules, mappings, courses);

    @Test
    void conversionUsesLargestApplicableThresholdAndPreA1BelowFirst() {
        when(rules.findByBankIdOrderBySkillAscMinPercentAsc(1L)).thenReturn(List.of(
                rule("READING", 20, A1), rule("READING", 50, B1), rule("READING", 100, C2)));
        assertEquals(PRE_A1, level("0"));
        assertEquals(PRE_A1, level("19.99"));
        assertEquals(A1, level("20"));
        assertEquals(A1, level("49.99"));
        assertEquals(B1, level("50"));
        assertEquals(B1, level("99.99"));
        assertEquals(C2, level("100"));
    }

    @Test
    void overallRoundsHalfUpAndWeightsSkillsEqually() {
        when(rules.findByBankIdOrderBySkillAscMinPercentAsc(1L)).thenReturn(List.of(
                rule("READING", 0, A2), rule("LISTENING", 0, B1), rule("GRAMMAR", 0, A2)));
        var two = scale.convert(1, Map.of("READING", BigDecimal.ZERO, "LISTENING", BigDecimal.ZERO));
        assertEquals(B1, two.overall().level());
        assertNull(two.overall().band());
        assertNull(two.skills().get("READING").band());
        var three = scale.convert(1, Map.of("READING", BigDecimal.ZERO, "LISTENING", BigDecimal.ZERO, "GRAMMAR", BigDecimal.ZERO));
        assertEquals(A2, three.overall().level());
    }

    @Test
    void missingRulesLeaveLevelUnknownAndOnlyPartialTableBlocksPublishing() {
        var percents = Map.of("READING", BigDecimal.ZERO, "GRAMMAR", BigDecimal.ZERO);
        var noRules = scale.convert(1, percents);
        assertNull(noRules.skills().get("READING").level());
        assertNull(noRules.overall().level());
        assertNull(scale.convert(1, Map.of()).overall().level());
        assertDoesNotThrow(() -> scale.requirePublishable(1, percents.keySet()));

        when(rules.findByBankIdOrderBySkillAscMinPercentAsc(1L)).thenReturn(List.of(rule("READING", 50, A1)));
        var partial = scale.convert(1, percents);
        assertEquals(PRE_A1, partial.skills().get("READING").level());
        assertNull(partial.skills().get("GRAMMAR").level());
        assertNull(partial.overall().level());
        var error = assertThrows(ApiException.class, () -> scale.requirePublishable(1, percents.keySet()));
        assertEquals("placement_level_rules_missing", error.getCode());
        assertEquals("placement_level_rules_missing", error.getFields().get("levelRules").code());
        assertDoesNotThrow(() -> scale.requirePublishable(1, Set.of("READING")));
    }

    @Test
    void recommendationsFetchMappingsAndCoursesInBatchesAndExcludeDrafts() {
        when(mappings.findAll()).thenReturn(List.of(new PlacementLevelCourse(B1, 10L), new PlacementLevelCourse(A1, 20L)));
        when(courses.summaries(List.of(10L, 20L))).thenReturn(Map.of(
                10L, new CourseSummary(10L, "b1", "B1", "PUBLISHED", "SELF_PACED"),
                20L, new CourseSummary(20L, "a1", "A1", "DRAFT", "SELF_PACED")));
        var result = scale.recommend(List.of(attempt(1, B1), attempt(2, B1), attempt(3, A1), attempt(4, null), attempt(5, C2)));
        assertEquals(Set.of(1L, 2L), result.keySet());
        assertEquals(10L, result.get(1L).courseId());
        verify(mappings).findAll();
        verify(courses).summaries(List.of(10L, 20L));
        verifyNoMoreInteractions(mappings, courses);
    }

    private CefrLevel level(String percent) {
        return scale.convert(1, Map.of("READING", new BigDecimal(percent))).skills().get("READING").level();
    }

    private PlacementLevelRule rule(String skill, int min, CefrLevel level) {
        return new PlacementLevelRule(1L, skill, min, level);
    }

    private PlacementAttempt attempt(long id, CefrLevel level) {
        var attempt = mock(PlacementAttempt.class);
        when(attempt.getId()).thenReturn(id);
        when(attempt.getOverallLevel()).thenReturn(level);
        return attempt;
    }
}
