package com.pps.smartenglish.commerce.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pps.smartenglish.commerce.service.PayosReconciliationJob;
import com.pps.smartenglish.support.ApiTestBase;
import com.pps.smartenglish.support.MutableClockConfig;
import com.pps.smartenglish.support.MutableClockConfig.MutableClock;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** Đợt 24/12: payOS với khóa mở kèm, tải đối soát và phản hồi lớn từ đối tác. */
@Import(MutableClockConfig.class)
class PayosBatch1224TesterTest extends ApiTestBase {

    private static final PayosStub PAYOS = new PayosStub();

    @Autowired PayosReconciliationJob reconciliation;
    @Autowired MutableClock clock;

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
        props.add("app.payment.payos.reconciliation.interval", () -> "PT1H");
    }

    @AfterEach
    void resetClock() {
        clock.reset();
        jdbc.update("update orders set next_payment_check_at = now() + interval '30 days' where provider = 'payos'");
    }

    @AfterAll
    static void stop() {
        PAYOS.close();
    }

    private long course(String mode) {
        long c = jdbc.queryForObject("insert into courses (slug, title, status, delivery_mode) values (?, 'Khóa', 'PUBLISHED', ?) returning id",
                Long.class, "pb-" + UUID.randomUUID(), mode);
        jdbc.update("insert into course_levels (course_id, code, title, status) values (?, 'A', 'A', 'PUBLISHED')", c);
        return c;
    }

    private long product(long course, List<Long> included) {
        long p = jdbc.queryForObject("insert into products (type, name, price_vnd, status, access_days) values ('LEVEL', 'Gói', 5000, 'ACTIVE', 30) returning id", Long.class);
        jdbc.update("insert into product_levels (product_id, level_id) select ?, id from course_levels where course_id = ?", p, course);
        var admin = admin();
        try {
            send(MockMvcRequestBuilders.put("/api/admin/products/" + p + "/bonus").contentType(MediaType.APPLICATION_JSON)
                    .content(json.writeValueAsString(Map.of("includedCourseIds", included, "choiceCourseIds", List.of(), "choiceMax", 0))), admin)
                    .andExpect(status().isOk());
        } catch (Exception e) {
            throw new AssertionError(e);
        }
        return p;
    }

    private String admin() {
        try {
            var u = register(newEmail(), "Password123!");
            jdbc.update("insert into user_roles (user_id, role_id) select ?, id from roles where code = 'ADMIN'", u.id());
            return login(u.email(), "Password123!").accessToken();
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

    private String order(Account u, long product) throws Exception {
        var res = send(MockMvcRequestBuilders.post("/api/orders").header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("productIds", List.of(product)))), u.accessToken())
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return json.readTree(res).get("code").asText();
    }

    private long providerCode(String order) {
        return jdbc.queryForObject("select provider_order_code from orders where code = ?", Long.class, order);
    }

    /** Webhook mất, đối soát cấp khóa chính và khóa kèm đúng một lần; webhook tới muộn không cấp thêm. */
    @Test
    void reconciledPayosOrderOpensBonusOnce() throws Exception {
        long main = course("SELF_PACED");
        long bonus = course("SELF_PACED");
        var u = register(newEmail(), "Password123!");
        String code = order(u, product(main, List.of(bonus)));
        String ref = UUID.randomUUID().toString();
        PAYOS.settled.put(providerCode(code), List.of(Map.of("amount", 5000, "reference", ref)));
        jdbc.update("update orders set next_payment_check_at = now() - interval '1 second' where code = ?", code);
        reconciliation.reconcile();
        String sql = "select count(*) from user_course_enrollments where user_id = ? and course_id in (?, ?) and expires_at < now() + interval '31 days'";
        assertThat(count(sql, u.id(), main, bonus)).isEqualTo(2);
        post("/api/payments/webhook/payos", PAYOS.webhook(providerCode(code), 5000, ref, true, "00"), newIp()).andExpect(status().isOk());
        post("/api/payments/webhook/payos", PAYOS.webhook(providerCode(code), 5000, ref + "x", true, "00"), newIp()).andExpect(status().isOk());
        assertThat(count(sql, u.id(), main, bonus)).isEqualTo(2);
        assertThat(count("select count(*) from enrollment_bonus_grants where user_id = ?", u.id())).isEqualTo(1);
    }

    /** D-258 (1): khóa đổi sang có lớp sau khi admin cài mở kèm thì không được mở kèm nữa. */
    @Test
    void courseSwitchedToClassBasedIsNoLongerABonus() throws Exception {
        long main = course("SELF_PACED");
        long bonus = course("SELF_PACED");
        long p = product(main, List.of(bonus));
        int patched = send(MockMvcRequestBuilders.patch("/api/admin/cms/courses/" + bonus).contentType(MediaType.APPLICATION_JSON)
                .content("{\"deliveryMode\":\"CLASS_BASED\"}"), admin()).andReturn().getResponse().getStatus();
        if (patched >= 400) {
            return; // chặn từ lúc đổi loại khóa cũng đạt
        }
        var u = register(newEmail(), "Password123!");
        String code = order(u, p);
        post("/api/payments/webhook/payos", PAYOS.webhook(providerCode(code), 5000, UUID.randomUUID().toString(), true, "00"), newIp())
                .andExpect(status().isOk());
        assertThat(count("select count(*) from user_course_enrollments where user_id = ? and course_id = ?", u.id(), bonus)).isZero();
    }

    /** Checklist P0-A: nhiều đơn bỏ dở không được chặn đơn đã trả tiền mà mất webhook. */
    @Test
    void manyAbandonedOrdersDoNotStarveAPaidOne() throws Exception {
        jdbc.update("update orders set next_payment_check_at = now() + interval '30 days' where provider = 'payos'");
        var u = register(newEmail(), "Password123!");
        String paid = order(u, product(course("SELF_PACED"), List.of()));
        jdbc.update("""
                insert into orders (user_id, code, status, total_vnd, expires_at, provider, provider_order_code, next_payment_check_at)
                select ?, 'AB' || g || '-' || ?, 'EXPIRED', 5000, now() - interval '20 minutes', 'payos', 800000000 + g, now()
                from generate_series(1, 500) g
                """, u.id(), u.id());
        jdbc.update("update orders set next_payment_check_at = now() where code = ?", paid);
        PAYOS.settled.put(providerCode(paid), List.of(Map.of("amount", 5000, "reference", UUID.randomUUID().toString())));
        var start = Instant.now();
        int minutes = 0;
        while (minutes < 180 && !"PAID".equals(jdbc.queryForObject("select status from orders where code = ?", String.class, paid))) {
            clock.set(start.plus(Duration.ofMinutes(minutes++)));
            reconciliation.reconcile();
        }
        assertThat(minutes).as("phút tới khi đơn đã trả tiền được đối soát, có 500 đơn bỏ dở").isLessThan(60);
    }

    /** Checklist P0-A: phản hồi từ đối tác phải có giới hạn kích thước. */
    @Test
    void oversizedPartnerResponseIsCutOff() throws Exception {
        var sent = new AtomicLong();
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", ex -> {
            ex.sendResponseHeaders(200, 0);
            byte[] chunk = new byte[64 * 1024];
            java.util.Arrays.fill(chunk, (byte) ' ');
            try (var out = ex.getResponseBody()) {
                for (int i = 0; i < 1024; i++) { // 64 MB
                    out.write(chunk);
                    sent.addAndGet(chunk.length);
                }
            }
        });
        server.start();
        try {
            var gateway = new PayosGateway(new ObjectMapper(), "c", "k", "s", "https://e.test/r", "https://e.test/c",
                    "http://127.0.0.1:" + server.getAddress().getPort(), Duration.ofSeconds(2), Duration.ofSeconds(20));
            assertThatThrownBy(() -> gateway.paidTransactions(1)).isInstanceOf(RuntimeException.class);
            assertThat(sent.get()).as("số byte đã nhận vào bộ nhớ").isLessThan(16L * 1024 * 1024);
        } finally {
            server.stop(0);
        }
    }
}
