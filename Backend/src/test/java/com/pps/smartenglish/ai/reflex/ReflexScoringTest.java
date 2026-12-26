package com.pps.smartenglish.ai.reflex;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.pps.smartenglish.ai.dto.ReflexCriterion;
import com.pps.smartenglish.ai.reflex.ReflexScoring.Evidence;
import java.util.List;
import org.junit.jupiter.api.Test;

/** D-177: điểm GV, DM, P và các cổng của rubric v3 kiểu Cambridge. */
class ReflexScoringTest {

    private static ReflexCriterion c(double... cps) {
        return new ReflexCriterion(java.util.Arrays.stream(cps).boxed().toList(), 100);
    }

    private static final ReflexCriterion FULL = c(1, 1, 1, 1, 1);
    private static final Evidence OK = new Evidence(30, 1.0, false);

    @Test
    void averagesCheckpointsAndFloorsTotalToFive() {
        var s = ReflexScoring.speaking(c(1, 1, 0.5, 1, 0.5), c(1, 1, 1, 0.5, 0.5), List.of(), 0, 83, OK);
        assertEquals(80, s.gv());
        assertEquals(80, s.dm());
        assertEquals(83, s.p());
        assertEquals(80, s.total()); // (80 + 80 + 83) / 3 = 81 -> bội số 5 thấp hơn
    }

    @Test
    void discourseAndPronunciationAreCappedAtNinetyButGrammarIsNot() {
        var s = ReflexScoring.speaking(FULL, FULL, List.of(), 0, 100, OK);
        assertEquals(100, s.gv());
        assertEquals(90, s.dm());
        assertEquals(90, s.p());
    }

    @Test
    void offTopicCapsOnlyDiscourse() {
        var s = ReflexScoring.speaking(FULL, FULL, List.of("C1"), 0, 80, OK);
        assertEquals(20, s.dm());
        assertEquals(100, s.gv());
        assertEquals(80, s.p());
    }

    @Test
    void twoRedGrammarErrorsCapGrammarAtSixtyAndDragDiscourseToGrammarPlusForty() {
        assertEquals(100, ReflexScoring.speaking(FULL, FULL, List.of(), 1, 80, OK).gv());
        var s = ReflexScoring.speaking(FULL, FULL, List.of(), 2, 80, OK);
        assertEquals(60, s.gv());
        assertEquals(90, s.dm()); // GV + 40 = 100, vẫn bị trần 90
        var low = ReflexScoring.speaking(c(1, 0.5, 0, 0, 0), FULL, List.of(), 0, 80, OK); // GV 30 -> DM tối đa 70
        assertEquals(30, low.gv());
        assertEquals(70, low.dm());
    }

    @Test
    void tooShortCapsDiscourseAndPronunciationBelowFifteenWordsOrEighteenForPicture() {
        var s = ReflexScoring.speaking(FULL, FULL, List.of(), 0, 85, new Evidence(14, 0.5, false));
        assertEquals(40, s.dm());
        assertEquals(40, s.p());
        assertEquals(100, s.gv());
        assertEquals(85, ReflexScoring.speaking(FULL, FULL, List.of(), 0, 85, new Evidence(15, 0.5, false)).p());
        assertEquals(40, ReflexScoring.speaking(FULL, FULL, List.of(), 0, 85, new Evidence(17, 0.5, true)).p());
        assertEquals(85, ReflexScoring.speaking(FULL, FULL, List.of(), 0, 85, new Evidence(18, 0.5, true)).p());
    }

    @Test
    void fewerThanFiveWordsScoresZeroEverywhere() {
        var s = ReflexScoring.speaking(FULL, FULL, List.of(), 0, 85, new Evidence(4, 0, false));
        assertEquals(new ReflexScoring.Scores(0, 0, 0, 0), s);
    }

    @Test
    void longPauseCapsDiscourse() {
        assertEquals(90, ReflexScoring.speaking(FULL, FULL, List.of(), 0, 80, new Evidence(30, 2.9, false)).dm());
        assertEquals(70, ReflexScoring.speaking(FULL, FULL, List.of(), 0, 80, new Evidence(30, 3.0, false)).dm());
        assertEquals(50, ReflexScoring.speaking(FULL, FULL, List.of(), 0, 80, new Evidence(30, 5.0, false)).dm());
    }

    @Test
    void modelCapIsHonoured() {
        var capped = new ReflexCriterion(List.of(1.0, 1.0, 1.0, 1.0, 1.0), 40);
        assertEquals(40, ReflexScoring.speaking(capped, FULL, List.of(), 0, 80, OK).gv());
    }

    @Test
    void malformedCheckpointsAreRejectedNotDefaulted() {
        assertThrows(IllegalArgumentException.class, () -> ReflexScoring.speaking(c(1, 1, 1), FULL, List.of(), 0, 80, OK));
        assertThrows(IllegalArgumentException.class, () -> ReflexScoring.speaking(c(1, 1, 1, 1, 0.7), FULL, List.of(), 0, 80, OK));
    }

    @Test
    void writingStepScoresGrammarOnly() {
        assertEquals(100, ReflexScoring.writing(FULL, List.of(), 0, 20));
        assertEquals(40, ReflexScoring.writing(FULL, List.of(), 0, 14)); // SHORT dưới 15 từ
        assertEquals(0, ReflexScoring.writing(FULL, List.of(), 0, 4));
        assertEquals(20, ReflexScoring.writing(FULL, List.of("C1"), 0, 40));
        assertEquals(60, ReflexScoring.writing(FULL, List.of(), 2, 40));
    }

    @Test
    void longestPauseIgnoresSilenceBeforeFirstAndAfterLastWord() {
        assertEquals(0, ReflexScoring.longestPause(List.of(new double[] {5, 6})));
        assertEquals(2.5, ReflexScoring.longestPause(List.of(new double[] {5, 6}, new double[] {6.2, 7}, new double[] {9.5, 10})), 1e-9);
    }
}
