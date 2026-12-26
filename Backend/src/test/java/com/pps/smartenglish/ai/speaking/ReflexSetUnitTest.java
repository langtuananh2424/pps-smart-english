package com.pps.smartenglish.ai.speaking;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pps.smartenglish.ai.config.SpeakingReflexProperties;
import com.pps.smartenglish.ai.service.AttemptCreditSink;
import com.pps.smartenglish.ai.speaking.EngineModels.Transcript;
import com.pps.smartenglish.ai.speaking.ReflexSetResults.Meaning;
import com.pps.smartenglish.ai.speaking.SpeakingQuestionSource.SpeakingQuestion;
import com.pps.smartenglish.ai.speaking.SpeakingScorer.Pronunciation;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/** D-197, D-198: nhãn phản xạ theo ngưỡng cấu hình, chấm engine-only, chốt điểm câu, reflexMs ngoài khoảng. Thuần, không cần Docker. */
class ReflexSetUnitTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final SpeakingReflexProperties PROPS =
            new SpeakingReflexProperties(5, 10, 15, 30, 30, 3, 2000, 4000, 1.0, Duration.ofSeconds(3), Duration.ofMinutes(15), 1500);
    private static final SpeakingProperties SPEAKING = new SpeakingProperties("fake", "", "", 2, Duration.ofSeconds(5), Duration.ofSeconds(180),
            Duration.ofMinutes(10), Duration.ofHours(1), 30, true, new SpeakingProperties.Unclear(3, 5, 0.5, 0.5),
            new SpeakingProperties.Bands(1.0, 0.6, 1.0, "0.95=9,0.9=8,0.85=7,0.78=6,0.7=5,0.6=4,0.5=3,0.4=2", "140=8,120=7,100=6,80=5,60=4,40=3,20=2",
                    "1=8,2=7,4=6,6=5,8=4,12=3,16=2", "0.85=8,0.75=7,0.65=6,0.55=5,0.45=4,0.35=3,0.25=2"), 9.0,
            Duration.ofSeconds(1), Duration.ofSeconds(5));

    @Test
    void speedLabelFollowsConfigurableThresholds() {
        assertNull(PROPS.speedOf(null));
        assertEquals("FAST", PROPS.speedOf(0));
        assertEquals("FAST", PROPS.speedOf(1999));
        assertEquals("NORMAL", PROPS.speedOf(2000));
        assertEquals("NORMAL", PROPS.speedOf(4000));
        assertEquals("SLOW", PROPS.speedOf(4001));
        var wide = new SpeakingReflexProperties(5, 10, 15, 30, 30, 3, 1000, 1500, 1.0, Duration.ofSeconds(3), Duration.ofMinutes(15), 1500);
        assertEquals("SLOW", wide.speedOf(1800));
    }

    @Test
    void invalidConfigurationFailsFast() {
        assertThrows(IllegalArgumentException.class, () -> new SpeakingReflexProperties(5, 10, 15, 30, 30, 3, 4000, 2000, 1.0, Duration.ofSeconds(3), Duration.ofMinutes(15), 1500));
        assertThrows(IllegalArgumentException.class, () -> new SpeakingReflexProperties(5, 4, 15, 30, 30, 3, 2000, 4000, 1.0, Duration.ofSeconds(3), Duration.ofMinutes(15), 1500));
    }

    @Test
    void strategyUsesEngineOnlyAndLeavesOverallEmptyUntilTheSetJobRuns() throws Exception {
        var strategy = new ReflexSetSpeakingStrategy(new SpeakingScorer(SPEAKING), PROPS);
        var in = JSON.createObjectNode().put("reflexType", SpeakingQuestion.REFLEX_SET).put("reflexMs", 2500);
        assertTrue(strategy.supports(in));
        assertFalse(strategy.supports(JSON.createObjectNode().put("reflexType", "VIDEO_CUE")));
        assertFalse(strategy.supports(JSON.createObjectNode()));
        // 2 từ: Nói thường sẽ UNCLEAR, câu phản xạ vẫn chấm
        var transcript = FakeSpeakingEngineClient.spoken(2, 0.1, 0.9);
        var graded = strategy.grade(new SpeakingGradingStrategy.Ctx(in, transcript, new Pronunciation(7, 0.9, List.of()), 2.0));
        var r = graded.result();
        assertEquals(SpeakingSubmission.GRADED, r.status());
        assertNull(r.overall());
        assertEquals(0.9, r.pronunciationScore());
        assertEquals("NORMAL", r.reflex().speed());
        assertEquals(2500, r.reflex().ms());
    }

    @Test
    void videoReflexStrategyNoLongerClaimsReflexSetInput() {
        var video = new ReflexSpeakingStrategy(null, null, null);
        assertFalse(video.supports(JSON.createObjectNode().put("reflexType", SpeakingQuestion.REFLEX_SET)));
        assertTrue(video.supports(JSON.createObjectNode().put("reflexType", "VIDEO_CUE")));
    }

    @Test
    void settleWritesMeaningAndPushesTheMeanOfThreeIndicators() {
        var repo = mock(SpeakingSubmissionRepository.class);
        var sink = mock(AttemptCreditSink.class);
        var results = new ReflexSetResults(repo, sink, SPEAKING, JSON, Clock.fixed(Instant.EPOCH, ZoneOffset.UTC), mock(com.pps.smartenglish.ai.service.AiQuotaService.class));
        // phát âm 0.9, trôi chảy band 6.3 / 9 = 0.7
        var sub = submission(7, 70, "{\"status\":\"GRADED\",\"pronunciationScore\":0.9,\"fluency\":{\"band\":6.3},\"reflex\":{\"ms\":1000}}");
        when(repo.findByAttemptIdOrderByIdAsc(5L)).thenReturn(List.of(sub));
        when(repo.updateResult(eq(7L), any(JsonNode.class), any())).thenReturn(1);

        results.settle(5, Map.of(7L, new Meaning("PARTIAL", "Thiếu ý.")), null);

        var captor = ArgumentCaptor.forClass(JsonNode.class);
        verify(repo).updateResult(eq(7L), captor.capture(), any());
        assertEquals("PARTIAL", captor.getValue().path("reflex").path("meaning").asText());
        assertEquals("Thiếu ý.", captor.getValue().path("reflex").path("meaningNote").asText());
        var credit = ArgumentCaptor.forClass(BigDecimal.class);
        verify(sink).applyCredit(eq(5L), eq(70L), credit.capture());
        assertEquals(new BigDecimal("0.7000"), credit.getValue()); // (0.9 + 0.7 + 0.5) / 3
        assertEquals(6.3, captor.getValue().path("overall").asDouble(), 1e-9);
    }

    @Test
    void settleOneOnlyClosesTheGivenSubmission() {
        var repo = mock(SpeakingSubmissionRepository.class);
        var sink = mock(AttemptCreditSink.class);
        var results = new ReflexSetResults(repo, sink, SPEAKING, JSON, Clock.fixed(Instant.EPOCH, ZoneOffset.UTC), mock(com.pps.smartenglish.ai.service.AiQuotaService.class));
        var a = submission(7, 70, "{\"status\":\"GRADED\",\"pronunciationScore\":0.9,\"fluency\":{\"band\":6.3},\"reflex\":{}}");
        var b = submission(8, 80, "{\"status\":\"GRADED\",\"pronunciationScore\":0.5,\"fluency\":{\"band\":4.5},\"reflex\":{}}");
        when(repo.findByAttemptIdOrderByIdAsc(5L)).thenReturn(List.of(a, b));
        when(repo.updateResult(eq(8L), any(JsonNode.class), any())).thenReturn(1);

        results.settleOne(5, 8);

        verify(repo, never()).updateResult(eq(7L), any(JsonNode.class), any());
        verify(sink).applyCredit(eq(5L), eq(80L), any());
        verify(sink, never()).applyCredit(eq(5L), eq(70L), any());
    }

    @Test
    void settleWithoutMeaningUsesTwoIndicatorsAndNotesWhy() {
        var repo = mock(SpeakingSubmissionRepository.class);
        var sink = mock(AttemptCreditSink.class);
        var results = new ReflexSetResults(repo, sink, SPEAKING, JSON, Clock.fixed(Instant.EPOCH, ZoneOffset.UTC), mock(com.pps.smartenglish.ai.service.AiQuotaService.class));
        var sub = submission(7, 70, "{\"status\":\"GRADED\",\"pronunciationScore\":0.9,\"fluency\":{\"band\":6.3},\"reflex\":{}}");
        when(repo.findByAttemptIdOrderByIdAsc(5L)).thenReturn(List.of(sub));
        when(repo.updateResult(anyLong(), any(JsonNode.class), any())).thenReturn(1);

        results.settle(5, Map.of(), "Chưa chấm vì hết lượt");

        var captor = ArgumentCaptor.forClass(JsonNode.class);
        verify(repo).updateResult(eq(7L), captor.capture(), any());
        assertEquals("Chưa chấm vì hết lượt", captor.getValue().path("reflex").path("meaningNote").asText());
        var credit = ArgumentCaptor.forClass(BigDecimal.class);
        verify(sink).applyCredit(eq(5L), eq(70L), credit.capture());
        assertEquals(new BigDecimal("0.8000"), credit.getValue()); // (0.9 + 0.7) / 2
    }

    @Test
    void refundChargeOnlyGivesBackChargedJobs() {
        var quota = mock(com.pps.smartenglish.ai.service.AiQuotaService.class);
        var results = new ReflexSetResults(mock(SpeakingSubmissionRepository.class), mock(AttemptCreditSink.class), SPEAKING, JSON, Clock.systemUTC(), quota);
        var charged = mock(com.pps.smartenglish.ai.domain.AiJob.class);
        when(charged.isCharged()).thenReturn(true);
        results.refundCharge(charged);
        verify(quota).refund(charged);
        var free = mock(com.pps.smartenglish.ai.domain.AiJob.class);
        results.refundCharge(free);
        verify(quota, never()).refund(free);
    }

    @Test
    void settleSkipsQuestionsAlreadySettledOrNotGraded() {
        var repo = mock(SpeakingSubmissionRepository.class);
        var sink = mock(AttemptCreditSink.class);
        var results = new ReflexSetResults(repo, sink, SPEAKING, JSON, Clock.fixed(Instant.EPOCH, ZoneOffset.UTC), mock(com.pps.smartenglish.ai.service.AiQuotaService.class));
        var settled = submission(1, 10, "{\"status\":\"GRADED\",\"overall\":5.0,\"reflex\":{}}");
        var unclear = submission(2, 20, "{\"status\":\"UNCLEAR\"}");
        when(repo.findByAttemptIdOrderByIdAsc(5L)).thenReturn(List.of(settled, unclear));

        results.settle(5, Map.of(), null);

        verify(repo, never()).updateResult(anyLong(), any(JsonNode.class), any());
        verify(sink, never()).applyCredit(anyLong(), anyLong(), any());
    }

    private static SpeakingSubmission submission(long id, long questionId, String result) {
        var s = mock(SpeakingSubmission.class);
        when(s.getId()).thenReturn(id);
        when(s.getQuestionId()).thenReturn(questionId);
        try {
            var node = JSON.readTree(result);
            when(s.getResult()).thenReturn(node);
            when(s.getStatus()).thenReturn(node.path("status").asText());
        } catch (Exception e) {
            throw new IllegalArgumentException(e);
        }
        return s;
    }

    @Test
    void reflexMsIsKeptOnlyInsideZeroToMaxSecondsAndOnlyForReflexQuestions() {
        var reflexQuestion = new SpeakingQuestion(1, 1, "p", List.of(), 20, "c", 1L, 3, false, SpeakingQuestion.REFLEX_SET);
        var plain = new SpeakingQuestion(2, 1, "p", List.of(), 20, "c", 1L, 0, false, null);
        var s = mock(SpeakingSubmission.class);
        when(s.getMaxSeconds()).thenReturn(20);
        assertEquals(0, SpeakingService.validReflexMs(reflexQuestion, s, 0));
        assertEquals(20_000, SpeakingService.validReflexMs(reflexQuestion, s, 20_000));
        assertNull(SpeakingService.validReflexMs(reflexQuestion, s, 20_001));
        assertNull(SpeakingService.validReflexMs(reflexQuestion, s, -1));
        assertNull(SpeakingService.validReflexMs(reflexQuestion, s, null));
        assertNull(SpeakingService.validReflexMs(plain, s, 500));
        assertNull(SpeakingService.validReflexMs(reflexQuestion, s, Integer.MAX_VALUE));
    }
}
