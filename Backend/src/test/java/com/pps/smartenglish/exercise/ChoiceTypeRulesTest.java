package com.pps.smartenglish.exercise;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.pps.smartenglish.exercise.domain.QuestionGroup;
import com.pps.smartenglish.exercise.domain.QuestionType;
import org.junit.jupiter.api.Test;

/** D-202: quiz video theo nhóm có video; TFNG/YNNG gắn nhóm nên không vào Luyện thêm. */
class ChoiceTypeRulesTest {
    private static QuestionGroup group(Long asset, String youtube) {
        var g = new QuestionGroup(1L, 0, "g", null, null);
        g.setVideoAssetId(asset);
        g.setVideoYoutubeId(youtube);
        return g;
    }

    @Test
    void choiceQuestionIsVideoQuizOnlyInAGroupWithVideo() {
        assertTrue(group(5L, null).isVideoQuiz(QuestionType.CHOICE_ONE));
        assertTrue(group(null, "abc").isVideoQuiz(QuestionType.CHOICE_MANY));
        assertFalse(group(null, null).isVideoQuiz(QuestionType.CHOICE_ONE));
        assertFalse(group(5L, null).isVideoQuiz(QuestionType.TRUE_FALSE));
    }

    @Test
    void onlyTfngAndYnngTrueFalseAreGroupBound() {
        assertFalse(QuestionType.TRUE_FALSE.groupBound("TF"));
        assertTrue(QuestionType.TRUE_FALSE.groupBound("TFNG"));
        assertTrue(QuestionType.TRUE_FALSE.groupBound("YNNG"));
        assertEquals(false, QuestionType.CHOICE_ONE.groupBound(null));
    }
}
