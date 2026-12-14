package com.pps.smartenglish.exercise.service;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.pps.smartenglish.exercise.domain.QuestionType;
import org.junit.jupiter.api.Test;

/** Tester D-202: Luyện thêm loại REWRITE như hai kiểu viết lại cũ; ORDER, PICK_IN_TEXT, FIX_ERROR vào như BUILD/LETTER_ORDER/IDENTIFY/SPOT_FIX. */
class ExtraKindD202TesterTest {

    @Test
    void rewriteIsExcludedAndTheOtherThreeAreAutoGraded() {
        assertFalse(ExtraKind.usable(QuestionType.REWRITE, null));
        assertFalse(ExtraKind.allTypes().contains("REWRITE"));
        for (var t : new QuestionType[] {QuestionType.ORDER, QuestionType.PICK_IN_TEXT, QuestionType.FIX_ERROR}) {
            assertTrue(ExtraKind.usable(t, null), t.name());
            assertTrue(ExtraKind.AUTO.types().contains(t.name()), t.name());
        }
    }
}
