package com.pps.smartenglish.ai.worker;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.pps.smartenglish.ai.config.AiProperties;
import com.pps.smartenglish.ai.domain.AiJob;
import com.pps.smartenglish.ai.domain.AiJobKind;
import com.pps.smartenglish.ai.repository.AiJobRepository;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

class AiJobClaimerTesterTest {

    private static AiJob job(long id, String status, int attempts) {
        var j = mock(AiJob.class);
        when(j.getId()).thenReturn(id);
        when(j.getKind()).thenReturn(AiJobKind.WRITING_GRADE);
        when(j.getStatus()).thenReturn(status);
        when(j.getAttempts()).thenReturn(attempts);
        return j;
    }

    /** Job đã đặt RUNNING trong cùng vòng lấy việc phải được trả về cho runner dù việc chốt một job khác bị lỗi. */
    @Test
    void failureWhileClosingOneJobDoesNotLoseTheOthers() {
        var stale = job(1, AiJob.RUNNING, 3);
        var fresh = job(2, AiJob.PENDING, 0);
        var jobs = mock(AiJobRepository.class);
        when(jobs.lockDue(any(), anyInt())).thenReturn(List.of(1L, 2L));
        when(jobs.findById(1L)).thenReturn(Optional.of(stale));
        when(jobs.findById(2L)).thenReturn(Optional.of(fresh));
        when(jobs.findAllById(any())).thenReturn(List.of(fresh));
        var finisher = mock(AiJobFinisher.class);
        when(finisher.fail(any(), anyBoolean(), any())).thenThrow(new IllegalStateException("listener failed"));
        var handler = mock(AiJobHandler.class);
        when(handler.kind()).thenReturn(AiJobKind.WRITING_GRADE);
        when(handler.maxExternalTime()).thenReturn(Duration.ZERO);
        var props = new AiProperties("fake", "m", "", 200, true, 1, false, Duration.ofSeconds(5), Duration.ofSeconds(60),
                Duration.ofHours(2), Duration.ofSeconds(20), new AiProperties.Breaker(5, Duration.ofSeconds(30)), null);
        var claimer = new AiJobClaimer(jobs, finisher, new TransactionTemplate(mock(PlatformTransactionManager.class)),
                Clock.systemUTC(), mock(ResultNotifier.class), List.of(handler), props);

        assertEquals(List.of(fresh), claimer.claim(10));
    }
}
