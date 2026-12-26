package com.pps.smartenglish.ai.worker;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pps.smartenglish.ai.config.AiProperties;
import com.pps.smartenglish.ai.domain.AiJob;
import com.pps.smartenglish.ai.domain.AiJobKind;
import com.pps.smartenglish.retention.config.RetentionProperties;
import com.pps.smartenglish.retention.service.NotificationService;
import com.pps.smartenglish.retention.service.RetentionListener;
import com.pps.smartenglish.retention.service.StreakService;
import com.pps.smartenglish.retention.service.XpService;
import com.pps.smartenglish.retention.service.badge.BadgeService;
import com.pps.smartenglish.shared.config.PostCommitTasks;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.boot.convert.ApplicationConversionService;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.transaction.event.TransactionalEventListenerFactory;

/** Tắt máy: job AI xong trong lúc chờ (app.ai.shutdown-wait) vẫn phải gửi được thông báo cho người học. */
class AiShutdownOrderTesterTest {

    private static <T> T bean(AnnotationConfigApplicationContext ctx, Class<T> type) {
        T m = mock(type);
        ctx.registerBean(type, () -> m);
        return m;
    }

    @Test
    void jobFinishingDuringShutdownStillNotifiesTheLearner() throws Exception {
        var started = new CountDownLatch(1);
        var job = mock(AiJob.class);
        when(job.getId()).thenReturn(5L);
        when(job.getUserId()).thenReturn(7L);
        when(job.getAttemptId()).thenReturn(9L);
        when(job.getRegradeItemId()).thenReturn(null);
        when(job.getKind()).thenReturn(AiJobKind.WRITING_GRADE);
        var claimer = mock(AiJobClaimer.class);
        when(claimer.claim(anyInt())).thenReturn(List.of(job));
        var finisher = mock(AiJobFinisher.class);
        when(finisher.complete(any(), any(), any())).thenReturn(true);
        var handler = mock(AiJobHandler.class);
        when(handler.kind()).thenReturn(AiJobKind.WRITING_GRADE);
        when(handler.execute(job)).thenAnswer(i -> {
            started.countDown();
            Thread.sleep(1500);
            return AiJobHandler.Completion.of("x", null);
        });
        var props = new AiProperties("fake", "m", "", 200, true, 1, false, Duration.ofSeconds(5), Duration.ofSeconds(60),
                Duration.ofHours(2), Duration.ofSeconds(20), new AiProperties.Breaker(5, Duration.ofSeconds(30)), null);

        var ctx = new AnnotationConfigApplicationContext();
        ctx.getBeanFactory().setConversionService(ApplicationConversionService.getSharedInstance());
        ctx.registerBean(TransactionalEventListenerFactory.class);
        ctx.registerBean(PostCommitTasks.class);
        bean(ctx, StreakService.class);
        bean(ctx, XpService.class);
        bean(ctx, BadgeService.class);
        bean(ctx, RetentionProperties.class);
        var notifications = bean(ctx, NotificationService.class);
        ctx.registerBean(RetentionListener.class);
        ctx.registerBean(AiJobRunner.class, () -> new AiJobRunner(claimer, finisher, mock(UsageRecorder.class), mock(ResultNotifier.class),
                new ObjectMapper(), List.of(handler), props, ctx, Clock.systemUTC()));
        ctx.refresh();
        ctx.getBean(AiJobRunner.class).tick();
        assertTrue(started.await(5, TimeUnit.SECONDS));

        ctx.close();

        verify(finisher).complete(any(), any(), any());
        verify(notifications).exerciseGraded(7L, 9L);
    }
}
