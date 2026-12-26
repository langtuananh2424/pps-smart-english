package com.pps.smartenglish.retention.service;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pps.smartenglish.retention.config.RetentionProperties;
import com.pps.smartenglish.retention.domain.PushSubscription;
import com.pps.smartenglish.retention.push.PushSender;
import com.pps.smartenglish.retention.repository.NotificationRepository;
import com.pps.smartenglish.retention.repository.PushSubscriptionRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** #34 (D-200): lọc push theo nhóm ở lô gửi hàng loạt, một truy vấn đầu nhận cho cả lô. */
class NotificationGroupDispatchTest {

    private final PushSubscriptionRepository subscriptions = mock(PushSubscriptionRepository.class);
    private final NotificationRepository repo = mock(NotificationRepository.class);
    private final NotificationWriter writer = mock(NotificationWriter.class);
    private final PushSender sender = mock(PushSender.class);
    private final Clock clock = Clock.systemUTC();
    private final PushDispatcher push = new PushDispatcher(subscriptions, repo, sender, clock,
            new RetentionProperties(null, false, null, List.of(), new RetentionProperties.Push(List.of(), 1, "", "", ""), null, null));
    private final NotificationService service = new NotificationService(repo, writer, push, new ObjectMapper(), clock);

    @AfterEach
    void stop() {
        push.shutdown();
    }

    @Test
    void mixedBatchSendsOnlyToSubscriptionsReturnedForEnabledUsersWithOneLookup() {
        when(writer.insertIfAbsent(anyLong(), any(), any(), anyString())).thenAnswer(c -> Optional.of(100 + c.getArgument(0, Long.class)));
        var enabledSub = new PushSubscription(2L, "https://push.test/2", new ObjectMapper().createObjectNode(), Instant.now());
        // repo (SQL) đã loại người 1 (tắt nhóm): chỉ trả đầu nhận của người 2
        when(subscriptions.findEnabledWebPushTargets(List.of(1L, 2L), "CLASS")).thenReturn(List.of(enabledSub));
        when(sender.send(any(), anyString(), any())).thenReturn(PushSender.Result.SENT);

        service.sessionReminder(List.of(1L, 2L), 9, 1_800_000_000_000L);

        verify(writer).insertIfAbsent(eq(1L), any(), any(), anyString());
        verify(writer).insertIfAbsent(eq(2L), any(), any(), anyString());
        verify(subscriptions).findEnabledWebPushTargets(List.of(1L, 2L), "CLASS");
        verifyNoMoreInteractions(subscriptions);
        verify(sender, timeout(2000)).send(eq(enabledSub), anyString(), any());
        verify(repo, timeout(2000)).markSent(eq(102L), any());
        verify(repo, never()).markSent(eq(101L), any());
    }

    @Test
    void allDuplicatesSkippedMeansNoPushLookup() {
        when(writer.insertIfAbsent(anyLong(), any(), any(), anyString())).thenReturn(Optional.empty());

        service.assignmentDue(List.of(1L, 2L, 3L), 1, 1);

        verifyNoInteractions(subscriptions, sender);
    }
}
