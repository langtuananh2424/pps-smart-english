package com.pps.smartenglish.commerce.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.commerce.service.PayosReconciliationJob;
import com.pps.smartenglish.support.ApiTestBase;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

class PayosCommerceTest extends ApiTestBase {

    private static final PayosStub PAYOS = new PayosStub();
    private static final long TOTAL = 5000;
    private static final int QUOTA = 10;

    @Autowired PayosReconciliationJob reconciliation;

    @DynamicPropertySource
    static void payosSettings(DynamicPropertyRegistry props) {
        props.add("app.payment.provider", () -> "payos");
        props.add("app.payment.payos.enabled", () -> true);
        props.add("app.payment.payos.base-url", PAYOS::url);
        props.add("app.payment.payos.client-id", () -> PayosStub.CLIENT);
        props.add("app.payment.payos.api-key", () -> PayosStub.KEY);
        props.add("app.payment.payos.checksum-key", () -> PayosStub.CHECKSUM);
        props.add("app.payment.payos.return-url", () -> PayosStub.RETURN);
        props.add("app.payment.payos.cancel-url", () -> PayosStub.CANCEL);
        props.add("app.payment.payos.request-timeout", () -> "PT4S");
        props.add("app.payment.payos.reconciliation.interval", () -> "PT1H");
    }

    @BeforeEach
    void resetGateway() {
        PAYOS.rejectCreate = false;
        PAYOS.releaseCreate = null;
        PAYOS.creating = new CountDownLatch(1);
        PAYOS.creates.set(0);
        PAYOS.reads.clear();
        PAYOS.failedReads.clear();
        PAYOS.settled.clear();
        jdbc.update("update orders set next_payment_check_at = now() + interval '1 hour' where provider = 'payos'");
    }

    @AfterAll
    static void stopGateway() {
        PAYOS.close();
    }

    @Test
    void storesLinkAndShowsExactPaymentDetails() throws Exception {
        var buyer = buyer();
        long product = addon();
        String key = key();
        var first = place(buyer, product, key);
        var order = created(first);
        String code = order.path("code").asText();
        assertThat(order.at("/payment/simulatable").asBoolean()).isFalse();
        assertThat(created(place(buyer, product, key))).isEqualTo(order);
        assertThat(created(place(buyer, product, key()))).isEqualTo(order);
        place(buyer, addon(), key).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("idempotency_key_reused"));
        assertThat(PAYOS.creates.get()).isEqualTo(1);
        assertThat(jdbc.queryForObject("select payment_link_id from orders where code = ?", String.class, code))
                .isEqualTo("link-" + providerCode(code));
        send(get("/api/orders/" + code), buyer.accessToken()).andExpect(status().isOk())
                .andExpect(jsonPath("$.transferContent").value(PayosStub.TRANSFER))
                .andExpect(jsonPath("$.payment.qrContent").value("QR-raw-from-payos"))
                .andExpect(jsonPath("$.totalVnd").value((int) TOTAL));
        send(MockMvcRequestBuilders.post("/api/dev/payments/" + code + "/pay"), buyer.accessToken()).andExpect(status().isNotFound());
    }

    @Test
    void upstreamErrorDiscardsFailedKeyAndRetryCreatesNewOrder() throws Exception {
        var buyer = buyer();
        long product = addon();
        var key = key();
        PAYOS.rejectCreate = true;
        place(buyer, product, key).andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error.code").value("payment_unavailable"));
        long failed = PAYOS.request.path("orderCode").asLong();
        assertThat(count("select count(*) from orders where provider_order_code = ? and status = 'EXPIRED' and qr_content is null",
                failed)).isEqualTo(1);
        PAYOS.rejectCreate = false;
        String code = created(place(buyer, product, key)).path("code").asText();
        assertThat(providerCode(code)).isNotEqualTo(failed);
        assertThat(PAYOS.creates.get()).isEqualTo(2);
    }

    @Test
    void timedOutLinkDoesNotLeaveAReusableOrderWithoutQr() throws Exception {
        var buyer = buyer();
        var key = key();
        long product = addon();
        var gate = new CountDownLatch(1);
        PAYOS.releaseCreate = gate;
        try {
            place(buyer, product, key).andExpect(status().isServiceUnavailable())
                    .andExpect(jsonPath("$.error.code").value("payment_unavailable"));
        } finally {
            gate.countDown();
        }
        long failed = PAYOS.request.path("orderCode").asLong();
        var created = created(place(buyer, product, key));
        assertThat(providerCode(created.path("code").asText())).isNotEqualTo(failed);
        assertThat(count("select count(*) from orders where provider_order_code = ? and status = 'EXPIRED'", failed)).isEqualTo(1);
    }

    @Test
    void twoKeysAndConcurrentReplayShareOneLinkWithoutHoldingDatabaseLocks() throws Exception {
        var buyer = buyer();
        long product = addon();
        String key = key();
        var gate = new CountDownLatch(1);
        PAYOS.releaseCreate = gate;
        try (var executor = Executors.newFixedThreadPool(3)) {
            try {
                var first = executor.submit(() -> created(place(buyer, product, key)));
                assertThat(PAYOS.creating.await(4, TimeUnit.SECONDS)).isTrue();
                assertThat(jdbc.queryForObject("select id from users where id = ? for update nowait", Long.class, buyer.id()))
                        .isEqualTo(buyer.id());
                var replay = executor.submit(() -> created(place(buyer, product, key)));
                var secondKey = executor.submit(() -> created(place(buyer, product, key())));
                gate.countDown();
                var response = first.get(8, TimeUnit.SECONDS);
                assertThat(replay.get(8, TimeUnit.SECONDS)).isEqualTo(response);
                assertThat(secondKey.get(8, TimeUnit.SECONDS)).isEqualTo(response);
            } finally {
                gate.countDown();
            }
        }
        assertThat(PAYOS.creates.get()).isEqualTo(1);
        assertThat(count("select count(*) from orders where user_id = ?", buyer.id())).isEqualTo(1);
    }

    @Test
    void webhookVerifiesSignatureAndIgnoresUnsuccessfulOrUnknownOrders() throws Exception {
        var buyer = buyer();
        long code = providerCode(create(buyer));
        String reference = key();
        var signed = PAYOS.webhook(code, TOTAL, reference, true, "00");
        var tampered = signed.deepCopy().put("signature", "0".repeat(64));
        webhook(tampered).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.error.code").value("invalid_signature"));
        webhook(PAYOS.webhook(code, TOTAL, reference, false, "00"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.result").value("IGNORED"));
        webhook(PAYOS.webhook(code, TOTAL, reference, true, "01"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.result").value("IGNORED"));
        webhook(PAYOS.webhook(123, TOTAL, reference, true, "00"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.result").value("ORDER_NOT_FOUND"));
        webhook(signed).andExpect(status().isOk()).andExpect(jsonPath("$.result").value("APPLIED"));
        webhook(signed).andExpect(status().isOk()).andExpect(jsonPath("$.result").value("DUPLICATE"));
        assertActivatedOnce(buyer, reference);
    }

    @Test
    void expiredOrderIsActivatedOnceByConcurrentWebhooks() throws Exception {
        var buyer = buyer();
        String order = create(buyer);
        jdbc.update("update orders set status = 'EXPIRED', expires_at = now() - interval '1 hour' where code = ?", order);
        String reference = key();
        var body = PAYOS.webhook(providerCode(order), TOTAL, reference, true, "00");
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> webhook(body).andExpect(status().isOk()));
            var second = executor.submit(() -> webhook(body).andExpect(status().isOk()));
            first.get(8, TimeUnit.SECONDS);
            second.get(8, TimeUnit.SECONDS);
        }
        assertThat(orderStatus(order)).isEqualTo("PAID");
        assertActivatedOnce(buyer, reference);
    }

    @Test
    void mismatchAndCancelledOrderAreRecordedWithoutActivation() throws Exception {
        var buyer = buyer();
        String order = create(buyer);
        long code = providerCode(order);
        String mismatch = key();
        webhook(PAYOS.webhook(code, TOTAL - 1, mismatch, true, "00"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.result").value("MISMATCH"));
        assertThat(orderStatus(order)).isEqualTo("PENDING");
        jdbc.update("update orders set status = 'CANCELLED' where code = ?", order);
        String cancelled = key();
        webhook(PAYOS.webhook(code, TOTAL, cancelled, true, "00"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.result").value("ORDER_CANCELLED"));
        assertThat(orderStatus(order)).isEqualTo("CANCELLED");
        assertThat(count("select count(*) from payment_transactions where provider_ref in (?, ?)", mismatch, cancelled))
                .isEqualTo(2);
        assertThat(count("select count(*) from ai_quota_ledger where user_id = ?", buyer.id())).isZero();
    }

    @Test
    void reconciliationRecoversLostWebhookAndSharesItsReference() throws Exception {
        var buyer = buyer();
        String pending = create(buyer);
        String failed = create(buyer);
        String expired = create(buyer);
        String tooOld = create(buyer);
        long pendingCode = providerCode(pending);
        long expiredCode = providerCode(expired);
        String reference = key();
        jdbc.update("update orders set expires_at = now() - interval '1 hour', status = 'EXPIRED' where code = ?", expired);
        jdbc.update("update orders set expires_at = now() - interval '25 hours', status = 'EXPIRED' where code = ?", tooOld);
        jdbc.update("update orders set expires_at = now() - interval '2 hours' where code = ?", failed);
        jdbc.update("update orders set next_payment_check_at = now() where code in (?, ?, ?, ?)", pending, failed, expired, tooOld);
        PAYOS.failedReads.add(providerCode(failed));
        PAYOS.settled.put(expiredCode, List.of(Map.of("amount", TOTAL, "reference", reference)));

        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(reconciliation::reconcile);
            var second = executor.submit(reconciliation::reconcile);
            first.get(8, TimeUnit.SECONDS);
            second.get(8, TimeUnit.SECONDS);
        }
        reconciliation.reconcile();
        assertThat(PAYOS.reads.get(pendingCode).get()).isEqualTo(1);
        assertThat(PAYOS.reads.get(providerCode(failed)).get()).isEqualTo(1);
        assertThat(PAYOS.reads.get(expiredCode).get()).isEqualTo(1);
        assertThat(PAYOS.reads).doesNotContainKey(providerCode(tooOld));
        assertThat(orderStatus(expired)).isEqualTo("PAID");
        webhook(PAYOS.webhook(expiredCode, TOTAL, reference, true, "00"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.result").value("DUPLICATE"));
        assertActivatedOnce(buyer, reference);
    }

    private Account buyer() throws Exception {
        return register(newEmail(), "Password123!");
    }

    private long addon() {
        return jdbc.queryForObject("""
                insert into products (type, name, price_vnd, ai_quota, status)
                values ('AI_ADDON', 'Test payOS', ?, ?, 'ACTIVE') returning id
                """, Long.class, TOTAL, QUOTA);
    }

    private String create(Account buyer) throws Exception {
        return created(place(buyer, addon(), key())).path("code").asText();
    }

    private ResultActions place(Account buyer, long product, String key) throws Exception {
        return send(MockMvcRequestBuilders.post("/api/orders").header("Idempotency-Key", key).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("productIds", List.of(product)))), buyer.accessToken());
    }

    private JsonNode created(ResultActions result) throws Exception {
        return json.readTree(result.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
    }

    private ResultActions webhook(JsonNode body) throws Exception {
        return post("/api/payments/webhook/payos", body, newIp());
    }

    private long providerCode(String order) {
        return jdbc.queryForObject("select provider_order_code from orders where code = ?", Long.class, order);
    }

    private String orderStatus(String order) {
        return jdbc.queryForObject("select status from orders where code = ?", String.class, order);
    }

    private static String key() {
        return UUID.randomUUID().toString();
    }

    private void assertActivatedOnce(Account buyer, String reference) {
        assertThat(count("select balance from user_ai_quota where user_id = ?", buyer.id())).isEqualTo(QUOTA);
        assertThat(count("select count(*) from ai_quota_ledger where user_id = ? and reason = 'PURCHASE'", buyer.id()))
                .isEqualTo(1);
        assertThat(count("select count(*) from payment_transactions where provider = 'payos' and provider_ref = ?", reference))
                .isEqualTo(1);
    }
}
