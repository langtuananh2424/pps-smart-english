package com.pps.smartenglish.ai.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pps.smartenglish.ai.config.VideoReflexProperties;
import com.pps.smartenglish.ai.speaking.SpeakingSubmission;
import com.pps.smartenglish.ai.speaking.SpeakingSubmissionRepository;
import java.util.List;
import org.junit.jupiter.api.Test;

/** D-177 (tester): ngưỡng Đạt của câu đọc từ app.video-reflex.question-pass-pct, biên đúng ngưỡng, dữ liệu cũ. */
class D177ReflexOutcomesTesterTest {

    private static final ObjectMapper M = new ObjectMapper();

    private static SpeakingSubmission sub(long q, String status, String result) throws Exception {
        var s = mock(SpeakingSubmission.class);
        when(s.getQuestionId()).thenReturn(q);
        when(s.getStatus()).thenReturn(status);
        when(s.getResult()).thenReturn(result == null ? null : M.readTree(result));
        return s;
    }

    private static ReflexOutcomes outcomes(int passPct, int maxRecordings, SpeakingSubmission... rows) {
        var repo = mock(SpeakingSubmissionRepository.class);
        when(repo.findByAttemptIdOrderByIdAsc(1L)).thenReturn(List.of(rows));
        return new ReflexOutcomes(repo, new VideoReflexProperties(maxRecordings, 3, 70, 30, 60, passPct));
    }

    @Test
    void thresholdIsConfigurableAndInclusive() throws Exception {
        var row = sub(5, SpeakingSubmission.GRADED, "{\"scorePercent\":75,\"criteria\":[]}");
        assertTrue(outcomes(75, 3, row).byQuestion(1, List.of(5L)).get(5L).passed());
        assertFalse(outcomes(80, 3, row).byQuestion(1, List.of(5L)).get(5L).passed());
    }

    @Test
    void exhaustedOnlyWhenAllRecordingsUsedAndNotPassed() throws Exception {
        String low = "{\"scorePercent\":40,\"criteria\":[]}";
        var o = outcomes(70, 2, sub(5, SpeakingSubmission.GRADED, low), sub(5, SpeakingSubmission.GRADED, low)).byQuestion(1, List.of(5L, 6L));
        assertTrue(o.get(5L).exhausted());
        assertFalse(o.get(6L).exhausted()); // chưa ghi lần nào: chưa đạt, chưa hết lượt
        assertNull(o.get(6L).scorePercent());
    }

    @Test
    void legacyResultWithoutPercentOrCriteriaDoesNotThrow() throws Exception {
        var o = outcomes(70, 3, sub(5, SpeakingSubmission.GRADED, "{\"overall\":7.5,\"bands\":{}}"), sub(6, SpeakingSubmission.GRADED, null))
                .byQuestion(1, List.of(5L, 6L));
        assertNull(o.get(5L).scorePercent());
        assertEquals(List.of(), o.get(5L).criteria());
        assertNull(o.get(6L).scorePercent());
    }

    @Test
    void questionPassPctOutOfRangeIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new VideoReflexProperties(3, 3, 70, 30, 60, 0));
        assertThrows(IllegalArgumentException.class, () -> new VideoReflexProperties(3, 3, 70, 30, 60, 101));
    }
}
