package com.pps.smartenglish.exercise;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pps.smartenglish.exercise.domain.LayoutKind;
import com.pps.smartenglish.exercise.domain.QuestionFamily;
import com.pps.smartenglish.exercise.domain.QuestionType;
import org.junit.jupiter.api.Test;

/** D-202 / D-193: họ thống kê và bố cục của MATCH theo biến thể. */
class MatchFamilyTest {

    private static final ObjectMapper JSON = new ObjectMapper();

    @Test
    void familyFollowsVariant() throws Exception {
        assertEquals(QuestionFamily.CHOICE_FILL, QuestionType.MATCH.family(null));
        for (String v : new String[] {"MATCH_INFO", "MATCH_HEADINGS", "MATCH_FEATURES", "MATCH_ENDINGS", "MATCHING", "MAP"}) {
            assertEquals(QuestionFamily.IELTS, QuestionType.MATCH.family(v), v);
        }
    }

    @Test
    void layoutFollowsVariantOnlyForSingleItem() throws Exception {
        assertNull(QuestionType.MATCH.layoutKind(JSON.readTree("{\"items\":[],\"options\":[]}"), null));
        assertEquals(LayoutKind.OPTIONS, QuestionType.MATCH.layoutKind(JSON.readTree("{\"item\":\"x\"}"), "MATCH_HEADINGS"));
        assertEquals(LayoutKind.MAP, QuestionType.MATCH.layoutKind(JSON.readTree("{\"item\":\"x\"}"), "MAP"));
        assertEquals(LayoutKind.OPTIONS, QuestionType.MATCH.layoutKind(JSON.readTree("{\"item\":\"x\"}"), null));
    }
}
