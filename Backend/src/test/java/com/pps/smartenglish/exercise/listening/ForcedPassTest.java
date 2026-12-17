package com.pps.smartenglish.exercise.listening;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.pps.smartenglish.exercise.listening.ForcedPass.Attempt;
import com.pps.smartenglish.exercise.listening.ForcedPass.Part;
import com.pps.smartenglish.exercise.listening.ListeningDtos.RuleView;
import com.pps.smartenglish.exercise.listening.ListeningDtos.ThresholdInput;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** D-210, D-224: quy tắc đạt tích lũy, hàm thuần. */
class ForcedPassTest {

    private static final Map<Long, Integer> LIVE = Map.of(1L, 2, 2L, 2);

    private static RuleView total(int pct) {
        return new RuleView(null, 3, pct, 3, 2, List.of(), "TOTAL");
    }

    private static RuleView byPart(int pct1, int pct2) {
        return new RuleView(null, 3, 70, 3, 2, List.of(new ThresholdInput(1L, pct1), new ThresholdInput(2L, pct2)), "PART");
    }

    private static Attempt full(long id, int c1, int c2) {
        return new Attempt(id, 9, false, Map.of(1L, new Part(c1, 2), 2L, new Part(c2, 2)));
    }

    private static Attempt only(long id, long part, int c) {
        return new Attempt(id, 9, true, Map.of(part, new Part(c, 2)));
    }

    @Test
    void totalRuleNeedsEveryPartAndUsesLatestOfEach() {
        assertFalse(ForcedPass.passedEver(total(70), List.of(only(1, 1, 2)), LIVE), "mới một part thì chưa xét");
        assertTrue(ForcedPass.passedEver(total(70), List.of(only(1, 1, 2), only(2, 2, 2)), LIVE), "ghép từ hai lượt theo part");
        assertTrue(ForcedPass.passedEver(total(70), List.of(only(1, 1, 2), only(2, 2, 2), only(3, 1, 0)), LIVE), "đạt rồi không mất");
        assertFalse(ForcedPass.passedNow(total(70), List.of(only(1, 1, 2), only(2, 2, 2), only(3, 1, 0)), LIVE));
        assertTrue(ForcedPass.passedEver(total(70), List.of(full(1, 2, 2), full(2, 0, 0)), LIVE));
        assertFalse(ForcedPass.passedEver(total(70), List.of(full(1, 0, 0), only(2, 1, 2)), LIVE), "(2+0)/4 = 50%");
    }

    @Test
    void partRuleAccumulatesAcrossAttempts() {
        var rule = byPart(100, 100);
        assertFalse(ForcedPass.passedEver(rule, List.of(full(1, 2, 1)), LIVE));
        assertTrue(ForcedPass.passedEver(rule, List.of(full(1, 2, 1), only(2, 2, 2), full(3, 0, 0)), LIVE));
        assertFalse(ForcedPass.passedNow(rule, List.of(full(1, 2, 1), only(2, 2, 2), full(3, 0, 0)), LIVE));
        assertFalse(ForcedPass.passedEver(rule, List.of(only(1, 1, 2)), LIVE), "part 2 chưa làm thì chưa đạt");
    }

    @Test
    void partWithoutLiveQuestionsIsSkipped() {
        assertTrue(ForcedPass.passedEver(byPart(100, 100), List.of(only(1, 1, 2)), Map.of(1L, 2)));
    }

    @Test
    void snapshotCountsUndonePartsAsZeroOverFullSize() {
        var s = ForcedPass.snapshot(List.of(only(1, 1, 2)), LIVE);
        assertEquals(2, s.correct());
        assertEquals(4, s.total());
        assertFalse(s.allDone());
    }
}
