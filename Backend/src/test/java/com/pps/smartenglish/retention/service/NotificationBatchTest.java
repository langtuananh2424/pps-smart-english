package com.pps.smartenglish.retention.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pps.smartenglish.profile.domain.UserProfile;
import com.pps.smartenglish.retention.config.RetentionProperties;
import com.pps.smartenglish.retention.domain.Notification;
import com.pps.smartenglish.retention.push.PushSender;
import com.pps.smartenglish.retention.repository.NotificationRepository;
import com.pps.smartenglish.retention.repository.PushSubscriptionRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.stream.LongStream;
import org.junit.jupiter.api.Test;

class NotificationBatchTest {

    @Test
    void streakPushChecksSettingsOncePerBoundedBatchOfNewNotifications() {
        var subscriptions = mock(PushSubscriptionRepository.class);
        var notifications = mock(NotificationRepository.class);
        var writer = mock(NotificationWriter.class);
        var clock = Clock.systemUTC();
        var config = new RetentionProperties(null, false, null, List.of(),
                new RetentionProperties.Push(List.of(), 1, "", "", ""), null, null);
        var push = new PushDispatcher(subscriptions, notifications, mock(PushSender.class), clock, config);
        var service = new NotificationService(notifications, writer, push, new ObjectMapper(), clock);
        var profiles = LongStream.rangeClosed(1, 502).mapToObj(id -> new UserProfile(id, "Học viên")).toList();
        LocalDate day = LocalDate.of(2026, 12, 9);
        when(writer.insertIfAbsent(anyLong(), eq(Notification.Type.STREAK_REMINDER), any(), eq("STREAK:" + day)))
                .thenAnswer(call -> Optional.of(call.getArgument(0, Long.class)));
        when(writer.insertIfAbsent(eq(502L), eq(Notification.Type.STREAK_REMINDER), any(), eq("STREAK:" + day)))
                .thenReturn(Optional.empty());

        try {
            assertEquals(501, service.streakReminders(profiles, day, Duration.ofHours(4)));
            verify(subscriptions).findEnabledWebPushTargets(LongStream.rangeClosed(1, 500).boxed().toList(), "REMINDERS");
            verify(subscriptions).findEnabledWebPushTargets(List.of(501L), "REMINDERS");
            verifyNoMoreInteractions(subscriptions);
        } finally {
            push.shutdown();
        }
    }
}
