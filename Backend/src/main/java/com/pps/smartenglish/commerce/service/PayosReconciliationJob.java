package com.pps.smartenglish.commerce.service;

import com.pps.smartenglish.commerce.payment.PayosGateway;
import com.pps.smartenglish.commerce.repository.PaymentReconciliationRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "app.payment.payos", name = "enabled", havingValue = "true")
public class PayosReconciliationJob {

    private static final Logger log = LoggerFactory.getLogger(PayosReconciliationJob.class);

    private final PayosGateway gateway;
    private final PaymentReconciliationRepository payments;
    private final WebhookService webhooks;
    private final Clock clock;
    private final Duration lookback;
    private final Duration claimDelay;
    private final int batchSize;

    PayosReconciliationJob(PayosGateway gateway, PaymentReconciliationRepository payments, WebhookService webhooks,
                           Clock clock, @Value("${app.payment.payos.reconciliation.lookback:PT24H}") Duration lookback,
                           @Value("${app.payment.payos.reconciliation.batch-size:10}") int batchSize,
                           @Value("${app.payment.payos.request-timeout:PT10S}") Duration requestTimeout) {
        if (lookback.isNegative() || batchSize <= 0) {
            throw new IllegalStateException("Invalid payOS reconciliation lookback or batch size");
        }
        this.gateway = gateway;
        this.payments = payments;
        this.webhooks = webhooks;
        this.clock = clock;
        this.lookback = lookback;
        this.batchSize = batchSize;
        this.claimDelay = requestTimeout.plusMinutes(1);
    }

    @Scheduled(initialDelayString = "${app.payment.payos.reconciliation.interval:PT1M}",
            fixedDelayString = "${app.payment.payos.reconciliation.interval:PT1M}")
    public void reconcile() {
        for (int i = 0; i < batchSize; i++) {
            Instant now = Instant.now(clock);
            var due = payments.claimPayosOrder(now, now.minus(lookback), claimDelay);
            if (due.isEmpty()) {
                return;
            }
            long code = due.get();
            try {
                for (var paid : gateway.paidTransactions(code)) {
                    webhooks.process(gateway.providerCode(), paid, null);
                }
            } catch (RuntimeException e) {
                log.warn("payOS reconciliation failed for orderCode {} ({})", code, e.getClass().getSimpleName());
            }
        }
    }
}
