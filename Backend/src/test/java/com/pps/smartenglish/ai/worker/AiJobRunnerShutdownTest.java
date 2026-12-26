package com.pps.smartenglish.ai.worker;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pps.smartenglish.ai.config.AiProperties;
import com.pps.smartenglish.ai.domain.AiJob;
import com.pps.smartenglish.ai.domain.AiJobKind;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

class AiJobRunnerShutdownTest {

    @Test
    void shutdownWaitsForRunningJobsAndTakesNoMore() throws Exception {
        var done = new AtomicBoolean();
        var job = mock(AiJob.class);
        when(job.getKind()).thenReturn(AiJobKind.WRITING_GRADE);
        var claimer = mock(AiJobClaimer.class);
        when(claimer.claim(anyInt())).thenReturn(List.of(job));
        var handler = mock(AiJobHandler.class);
        when(handler.kind()).thenReturn(AiJobKind.WRITING_GRADE);
        when(handler.execute(job)).thenAnswer(i -> {
            Thread.sleep(300);
            done.set(true);
            return AiJobHandler.Completion.of("x", null);
        });
        var props = new AiProperties("fake", "m", "", 200, true, 1, false, Duration.ofSeconds(5), Duration.ofSeconds(60),
                Duration.ofHours(2), Duration.ofSeconds(20), new AiProperties.Breaker(5, Duration.ofSeconds(30)), null);
        var runner = new AiJobRunner(claimer, mock(AiJobFinisher.class), mock(UsageRecorder.class), mock(ResultNotifier.class),
                new ObjectMapper(), List.of(handler), props, mock(ApplicationEventPublisher.class), Clock.systemUTC());
        runner.tick();
        runner.shutdown();
        assertTrue(done.get(), "shutdown phải chờ job đang chạy");
        assertEquals(0, runner.tick());
        verify(claimer, times(1)).claim(anyInt());
    }
}
