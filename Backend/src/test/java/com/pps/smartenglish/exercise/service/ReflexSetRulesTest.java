package com.pps.smartenglish.exercise.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pps.smartenglish.ai.config.ReflexClipProperties;
import com.pps.smartenglish.ai.config.SpeakingReflexProperties;
import com.pps.smartenglish.ai.domain.AiTask;
import com.pps.smartenglish.ai.service.AiQuotaService;
import com.pps.smartenglish.exercise.domain.QuestionType;
import com.pps.smartenglish.exercise.repository.QuestionRepository;
import com.pps.smartenglish.shared.error.ApiException;
import java.time.Duration;
import org.junit.jupiter.api.Test;

/** D-183, D-198: kiểm khi xuất bản (không trộn kiểu, 5..10 câu) và cổng lượt lúc bắt đầu làm bộ. */
class ReflexSetRulesTest {

    private final QuestionRepository questions = mock(QuestionRepository.class);
    private final AiQuotaService quota = mock(AiQuotaService.class);
    private final ReflexSetRules rules = new ReflexSetRules(questions, quota,
            new SpeakingReflexProperties(5, 10, 15, 30, 30, 3, 2000, 4000, 1.0, Duration.ofSeconds(3), Duration.ofMinutes(15), 1500),
            new ReflexClipProperties(3, 3, 70, 10, 60, 30, 500, 3, 0.5, 0.4, 2500, 2500));

    private void bank(long reflex, long total) {
        when(questions.countByBankIdAndType(1L, QuestionType.SPEAKING_REFLEX.name())).thenReturn(reflex);
        when(questions.countByBankId(1L)).thenReturn(total);
    }

    @Test
    void bankWithoutReflexQuestionsIsIgnored() {
        bank(0, 3);
        assertDoesNotThrow(() -> rules.requirePublishable(1));
    }

    @Test
    void acceptsBoundarySizes() {
        bank(5, 5);
        assertDoesNotThrow(() -> rules.requirePublishable(1));
        bank(10, 10);
        assertDoesNotThrow(() -> rules.requirePublishable(1));
    }

    @Test
    void rejectsMixedTypesAndOutOfRangeSizes() {
        bank(5, 6);
        assertThrows(ApiException.class, () -> rules.requirePublishable(1));
        bank(4, 4);
        assertThrows(ApiException.class, () -> rules.requirePublishable(1));
        bank(11, 11);
        assertThrows(ApiException.class, () -> rules.requirePublishable(1));
    }

    @Test
    void publishedBankIsRecheckedAfterEditsButDraftIsNot() {
        bank(5, 6); // đã trộn dạng khác
        assertThrows(ApiException.class, () -> rules.requireStillValid(1, "PUBLISHED"));
        assertDoesNotThrow(() -> rules.requireStillValid(1, "DRAFT"));
        bank(11, 11);
        assertThrows(ApiException.class, () -> rules.requireStillValid(1, "PUBLISHED"));
    }

    @Test
    void startChecksQuotaOnlyForReflexBanks() {
        bank(0, 3);
        rules.requireQuotaToStart(9, 1, 2L);
        verify(quota, never()).requireAvailable(9, 2L, AiTask.REFLEX_SET);
        bank(5, 5);
        rules.requireQuotaToStart(9, 1, 2L);
        verify(quota).requireAvailable(9, 2L, AiTask.REFLEX_SET);
    }

    private void clip(long clipCount, long total, Long... groupIds) {
        when(questions.countByBankIdAndType(1L, QuestionType.REFLEX_CLIP.name())).thenReturn(clipCount);
        when(questions.countByBankId(1L)).thenReturn(total);
        var rows = new java.util.ArrayList<com.pps.smartenglish.exercise.domain.Question>();
        for (Long g : groupIds) {
            var q = mock(com.pps.smartenglish.exercise.domain.Question.class);
            when(q.getGroupId()).thenReturn(g);
            rows.add(q);
        }
        when(questions.findActiveByBankId(1L)).thenReturn(rows);
    }

    @Test
    void clipBankAcceptsOneGroupWithinLimit() {
        clip(3, 3, 7L, 7L, 7L);
        assertDoesNotThrow(() -> rules.requirePublishable(1));
    }

    @Test
    void clipBankRejectsMixedTypesTooManyQuestionsAndSeveralGroups() {
        clip(2, 3, 7L, 7L, 7L);
        assertThrows(ApiException.class, () -> rules.requirePublishable(1));
        clip(4, 4, 7L, 7L, 7L, 7L);
        assertThrows(ApiException.class, () -> rules.requirePublishable(1));
        clip(2, 2, 7L, 8L);
        assertThrows(ApiException.class, () -> rules.requirePublishable(1));
    }
}
