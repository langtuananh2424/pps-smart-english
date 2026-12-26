package com.pps.smartenglish.commerce;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pps.smartenglish.commerce.payment.FakePaymentGateway;
import com.pps.smartenglish.support.ApiTestBase;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.SimpleJdbcInsert;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/**
 * Tester: lockUser đổi sang FOR NO KEY UPDATE. Hai đơn khác nhau của cùng user cho cùng khóa thanh toán đồng thời phải kích hoạt tuần tự:
 * không lỗi trùng (user, khóa), không mất lượt gia hạn (hạn cộng đủ 2 lần), lượt AI cộng đủ, không cộng đôi.
 */
class D186ActivationRaceTesterTest extends ApiTestBase {

    @Autowired FakePaymentGateway fake;

    private long insert(String table, Map<String, Object> cols) {
        return new SimpleJdbcInsert(jdbc).withTableName(table).usingGeneratedKeyColumns("id")
                .usingColumns(cols.keySet().toArray(String[]::new)).executeAndReturnKey(cols).longValue();
    }

    private long product(String type, long price, Integer days, Integer ai, long... levelIds) {
        var cols = new HashMap<String, Object>(Map.of("type", type, "name", "SP " + UUID.randomUUID(), "price_vnd", price, "status", "ACTIVE"));
        cols.put("access_days", days);
        cols.put("ai_quota", ai);
        long id = insert("products", cols);
        for (long l : levelIds) {
            jdbc.update("insert into product_levels (product_id, level_id) values (?, ?)", id, l);
        }
        return id;
    }

    private String order(Account u, long... productIds) throws Exception {
        var req = MockMvcRequestBuilders.post("/api/orders").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("productIds", java.util.Arrays.stream(productIds).boxed().toList())))
                .header("Idempotency-Key", UUID.randomUUID().toString());
        String body = send(req, u.accessToken()).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return json.readTree(body).get("code").asText();
    }

    @Test
    void twoOrdersOfOneUserForTheSameCoursePaidConcurrentlyBothApplyWithoutLostRenewal() throws Exception {
        for (int round = 0; round < 3; round++) {
            long c = insert("courses", Map.of("slug", "race-" + UUID.randomUUID(), "title", "Khóa", "status", "PUBLISHED"));
            long lv = insert("course_levels", Map.of("course_id", c, "code", "A", "title", "Level A", "status", "PUBLISHED"));
            long a = product("LEVEL", 1000, 30, 0, lv);
            long b = product("LEVEL", 2000, 30, 0, lv);
            long addon1 = product("AI_ADDON", 300, null, 7);
            long addon2 = product("AI_ADDON", 400, null, 11);
            var u = register(newEmail(), "Password123!");
            jdbc.update("update users set email_verified_at = CURRENT_TIMESTAMP where id = ?", u.id());
            String o1 = order(u, a, addon1);
            String o2 = order(u, b, addon2);
            var payloads = List.of(fake.signedPaid(o1, 1300, "REF-R1-" + UUID.randomUUID()), fake.signedPaid(o2, 2400, "REF-R2-" + UUID.randomUUID()),
                    fake.signedPaid(o1, 1300, "REF-R3-" + UUID.randomUUID())); // cùng đơn o1, mã giao dịch khác: không cộng đôi
            var pool = Executors.newFixedThreadPool(payloads.size());
            var gate = new CountDownLatch(1);
            List<String> results = new ArrayList<>();
            try {
                var futures = payloads.stream().map(p -> pool.submit((Callable<String>) () -> {
                    gate.await();
                    var r = post("/api/payments/webhook/fake", p, newIp()).andReturn().getResponse();
                    return r.getStatus() + ":" + json.readTree(r.getContentAsString()).path("result").asText();
                })).toList();
                gate.countDown();
                for (var f : futures) {
                    results.add(f.get());
                }
            } finally {
                pool.shutdown();
            }
            assertEquals(2, results.stream().filter("200:APPLIED"::equals).count(), "round " + round + " " + results);
            assertEquals(1, results.stream().filter("200:ORDER_ALREADY_PAID"::equals).count(), "round " + round + " " + results);
            assertEquals(1, count("select count(*) from user_course_enrollments where user_id = ? and course_id = ?", u.id(), c));
            OffsetDateTime exp = jdbc.queryForObject("select expires_at from user_course_enrollments where user_id = ? and course_id = ?",
                    OffsetDateTime.class, u.id(), c);
            long days = Duration.between(Instant.now(), exp.toInstant()).toDays();
            assertTrue(days == 59 || days == 60, "hạn phải cộng đủ 2 x 30 ngày, nhận " + days + " " + results);
            assertEquals(18, count("select balance from user_ai_quota where user_id = ?", u.id()), results.toString());
            assertEquals(2, count("select count(*) from ai_quota_ledger where user_id = ? and reason = 'PURCHASE'", u.id()));
        }
    }
}
