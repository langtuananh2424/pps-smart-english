package com.pps.smartenglish.retention.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.retention.config.RetentionProperties;
import com.pps.smartenglish.retention.domain.NotificationGroup;
import com.pps.smartenglish.retention.domain.PushSubscription;
import com.pps.smartenglish.retention.push.PushSender;
import com.pps.smartenglish.retention.repository.NotificationRepository;
import com.pps.smartenglish.retention.repository.PushSubscriptionRepository;
import jakarta.annotation.PreDestroy;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;

/**
 * Gửi push tới mọi subscription của một người trên executor có giới hạn (bulkhead), không giữ transaction nào.
 * 404/410 thì xóa subscription; sent_at ghi khi có ít nhất một lần SENT.
 * shortcut: hàng chờ 1000 rồi chạy trên luồng gọi (CallerRuns) thay vì hàng đợi bền; push mất khi tắt máy giữa chừng, chấp nhận
 * được vì thông báo trong ứng dụng vẫn còn.
 */
@Service
public class PushDispatcher {

    private static final Logger log = LoggerFactory.getLogger(PushDispatcher.class);

    private final PushSubscriptionRepository subscriptions;
    private final NotificationRepository notifications;
    private final PushSender sender;
    private final Clock clock;
    private final ThreadPoolExecutor executor;

    PushDispatcher(PushSubscriptionRepository subscriptions, NotificationRepository notifications, PushSender sender, Clock clock,
                   RetentionProperties props) {
        this.subscriptions = subscriptions;
        this.notifications = notifications;
        this.sender = sender;
        this.clock = clock;
        int n = props.push().concurrency();
        this.executor = new ThreadPoolExecutor(n, n, 0L, TimeUnit.MILLISECONDS, new ArrayBlockingQueue<>(1000),
                Thread.ofPlatform().name("push-", 0).daemon().factory(), new ThreadPoolExecutor.CallerRunsPolicy());
    }

    void dispatch(NotificationGroup group, List<Delivery> deliveries, Duration ttl) {
        if (deliveries.isEmpty()) {
            return;
        }
        var recipients = deliveries.stream().map(Delivery::userId).distinct().toList();
        Map<Long, List<PushSubscription>> targets;
        try {
            targets = subscriptions.findEnabledWebPushTargets(recipients, group.name()).stream()
                    .collect(Collectors.groupingBy(PushSubscription::getUserId));
        } catch (DataAccessException e) {
            log.warn("Reading push endpoints failed: {}", e.getClass().getSimpleName());
            return;
        }
        deliveries.forEach(d -> dispatch(d, targets.getOrDefault(d.userId(), List.of()), ttl));
    }

    private void dispatch(Delivery delivery, List<PushSubscription> targets, Duration ttl) {
        if (targets.isEmpty()) {
            return;
        }
        String body = delivery.payload().toString();
        var sends = targets.stream()
                .map(s -> CompletableFuture.supplyAsync(() -> sendOne(s, body, ttl), executor))
                .toList();
        CompletableFuture.allOf(sends.toArray(CompletableFuture[]::new)).thenRun(() -> {
            if (sends.stream().anyMatch(f -> f.join() == PushSender.Result.SENT)) {
                notifications.markSent(delivery.notificationId(), Instant.now(clock));
            }
        });
    }

    record Delivery(long userId, long notificationId, JsonNode payload) {}

    private PushSender.Result sendOne(PushSubscription s, String body, Duration ttl) {
        try {
            PushSender.Result r = sender.send(s, body, ttl);
            if (r == PushSender.Result.GONE) {
                subscriptions.deleteBySubscriptionId(s.getId());
            }
            return r;
        } catch (RuntimeException e) {
            log.warn("Push send failed: {}", e.getClass().getSimpleName());
            return PushSender.Result.FAILED;
        }
    }

    @PreDestroy
    void shutdown() {
        executor.shutdown();
    }
}
