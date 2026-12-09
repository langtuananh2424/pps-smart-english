package com.pps.smartenglish.exercise.service;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.pps.smartenglish.exercise.domain.QuestionChoice;
import com.pps.smartenglish.exercise.validation.QuestionDraft.ChoiceDraft;
import java.util.List;
import org.junit.jupiter.api.Test;

/** D-196: đổi thuần hiển thị (data-size, data-pos) không tính là đổi nội dung chấm, nên không tăng answer version. */
class ChoiceDisplayChangeTest {

    private static final String OLD = "<img data-asset-id=\"7\" alt=\"mèo\" data-size=\"MD\" data-pos=\"center\">";

    private static List<QuestionChoice> stored() {
        return List.of(new QuestionChoice(1L, "A", "mèo", OLD, true, null));
    }

    private static List<ChoiceDraft> wanted(String html) {
        return List.of(new ChoiceDraft("A", "mèo", html, true, null));
    }

    @Test
    void sizeAndPositionOnlyChangeIsNotGradingChange() {
        var html = "<img data-asset-id=\"7\" alt=\"mèo\" data-size=\"LG\" data-pos=\"left\">";
        assertFalse(CmsQuestionService.sameChoices(wanted(html), stored()), "vẫn là thay đổi cần lưu");
        assertTrue(CmsQuestionService.sameChoices(wanted(html), stored(), true));
    }

    @Test
    void imageAltAndTextChangesStillCount() {
        assertFalse(CmsQuestionService.sameChoices(wanted("<img data-asset-id=\"8\" alt=\"mèo\" data-size=\"MD\" data-pos=\"center\">"), stored(), true));
        assertFalse(CmsQuestionService.sameChoices(wanted("<img data-asset-id=\"7\" alt=\"chó\" data-size=\"MD\" data-pos=\"center\">"), stored(), true));
        assertFalse(CmsQuestionService.sameChoices(List.of(new ChoiceDraft("A", "mèo", "<p>x</p>" + OLD, true, null)), stored(), true));
    }
}
