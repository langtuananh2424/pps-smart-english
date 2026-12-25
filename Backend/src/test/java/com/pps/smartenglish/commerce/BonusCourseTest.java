package com.pps.smartenglish.commerce;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pps.smartenglish.ai.domain.AiJobKind;
import com.pps.smartenglish.ai.domain.AiTask;
import com.pps.smartenglish.ai.repository.AiJobRepository;
import com.pps.smartenglish.ai.service.AiJobService;
import com.pps.smartenglish.ai.service.AiQuotaService;
import com.pps.smartenglish.commerce.payment.FakePaymentGateway;
import com.pps.smartenglish.commerce.service.CourseAccessGrants;
import com.pps.smartenglish.support.ApiTestBase;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.SimpleJdbcInsert;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.transaction.support.TransactionTemplate;

/** FR-COM-08, FR-AI-04, D-227: khóa mở kèm. */
class BonusCourseTest extends ApiTestBase {

    private static final String PASSWORD = "Password123!";

    @Autowired FakePaymentGateway fake;
    @Autowired CourseAccessGrants accessGrants;
    @Autowired AiQuotaService quota;
    @Autowired AiJobService aiJobs;
    @Autowired AiJobRepository jobs;
    @Autowired TransactionTemplate tx;

    private record Course(long id, long level, long topic, long examBank, long chapterBank) {}

    private long insert(String table, Map<String, Object> cols) {
        return new SimpleJdbcInsert(jdbc).withTableName(table).usingGeneratedKeyColumns("id")
                .usingColumns(cols.keySet().toArray(String[]::new)).executeAndReturnKey(cols).longValue();
    }

    private Course course() {
        long c = insert("courses", Map.of("slug", "bn-" + UUID.randomUUID(), "title", "Khóa", "status", "PUBLISHED"));
        jdbc.update("update courses set ai_period = 'WEEK', ai_period_quota = 100 where id = ?", c);
        long lv = insert("course_levels", Map.of("course_id", c, "code", "A", "title", "Level A", "status", "PUBLISHED"));
        long t = insert("topics", Map.of("level_id", lv, "title", "Topic", "is_free_trial", false, "status", "PUBLISHED"));
        long exam = bank(t);
        long chapter = bank(t);
        jdbc.update("update courses set exam_bank_id = ?, exam_unlock_percent = 0 where id = ?", exam, c);
        jdbc.update("update topics set chapter_test_bank_id = ? where id = ?", chapter, t);
        return new Course(c, lv, t, exam, chapter);
    }

    private long bank(long topic) {
        return insert("question_banks", Map.of("topic_id", topic, "title", "Thi", "is_trial", false, "status", "PUBLISHED", "mode", "EXAM"));
    }

    private long product(Course c, int days) {
        long id = insert("products", new HashMap<>(Map.of("type", "LEVEL", "name", "SP " + UUID.randomUUID(), "price_vnd", 1000L,
                "status", "ACTIVE", "access_days", days)));
        jdbc.update("insert into product_levels (product_id, level_id) values (?, ?)", id, c.level());
        return id;
    }

    private Account admin() throws Exception {
        var u = register(newEmail(), PASSWORD);
        jdbc.update("insert into user_roles (user_id, role_id) select ?, id from roles where code = 'ADMIN'", u.id());
        return login(u.email(), PASSWORD);
    }

    private ResultActions setBonus(Account admin, long product, List<Long> included, List<Long> choices, int max) throws Exception {
        var req = MockMvcRequestBuilders.put("/api/admin/products/" + product + "/bonus").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("includedCourseIds", included, "choiceCourseIds", choices, "choiceMax", max)));
        return send(req, admin.accessToken());
    }

    private ResultActions order(Account u, String key, List<Long> products, Map<Long, List<Long>> choices) throws Exception {
        var req = MockMvcRequestBuilders.post("/api/orders").contentType(MediaType.APPLICATION_JSON)
                .header("Idempotency-Key", key)
                .content(json.writeValueAsString(Map.of("productIds", products, "bonusChoices", choices)));
        return send(req, u.accessToken());
    }

    private String code(Account u, List<Long> products, Map<Long, List<Long>> choices) throws Exception {
        var body = order(u, UUID.randomUUID().toString(), products, choices).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return json.readTree(body).get("code").asText();
    }

    private void pay(String code, String reference) throws Exception {
        long amount = jdbc.queryForObject("select total_vnd from orders where code = ?", Long.class, code);
        post("/api/payments/webhook/fake", fake.signedPaid(code, amount, reference), newIp()).andExpect(status().isOk());
    }

    private void buy(Account u, long product) throws Exception {
        pay(code(u, List.of(product), Map.of()), "R-" + UUID.randomUUID());
    }

    private Instant expiry(Account u, Course c) {
        var t = jdbc.queryForObject("select expires_at from user_course_enrollments where user_id = ? and course_id = ?",
                OffsetDateTime.class, u.id(), c.id());
        return t.toInstant();
    }

    private void setExpiry(Account u, Course c, Instant at) {
        jdbc.update("update user_course_enrollments set expires_at = ? where user_id = ? and course_id = ?",
                OffsetDateTime.ofInstant(at, ZoneOffset.UTC), u.id(), c.id());
    }

    private int enrolled(Account u, Course c) {
        return count("select count(*) from user_course_enrollments where user_id = ? and course_id = ?", u.id(), c.id());
    }

    private ResultActions start(Account u, long bank) throws Exception {
        return send(MockMvcRequestBuilders.post("/api/banks/" + bank + "/attempts").contentType(MediaType.APPLICATION_JSON)
                .content("{}"), u.accessToken());
    }

    private AiQuotaService.Overview overview(Account u) {
        return quota.overview(u.id());
    }

    /** Trừ lượt cho một tác vụ trong khóa, trả id job. */
    private long charge(Account u, Course c) {
        return aiJobs.enqueueCharged(u.id(), AiJobKind.WRITING_GRADE, json.createObjectNode(), null, null,
                AiTask.WRITING_TASK2, c.id()).orElseThrow();
    }

    private long walletOf(long job) {
        return jdbc.queryForObject("select course_id from ai_jobs where id = ?", Long.class, job);
    }

    @Test
    void adminConfiguresBonusAndInvalidSetupsAreRejected() throws Exception {
        var admin = admin();
        var main = course();
        var a = course();
        var b = course();
        var classCourse = course();
        jdbc.update("update courses set delivery_mode = 'CLASS_BASED' where id = ?", classCourse.id());
        long p = product(main, 30);

        for (var bad : List.of(List.of(main.id()), List.of(classCourse.id()), List.of(999_999_999L))) {
            setBonus(admin, p, bad, List.of(), 0).andExpect(status().isBadRequest());
            setBonus(admin, p, List.of(), bad, 1).andExpect(status().isBadRequest());
        }
        setBonus(admin, p, List.of(a.id()), List.of(a.id()), 1).andExpect(status().isBadRequest());
        setBonus(admin, p, List.of(), List.of(a.id()), 2).andExpect(status().isBadRequest());
        setBonus(admin, p, List.of(), List.of(a.id()), 0).andExpect(status().isBadRequest());
        setBonus(admin, p, List.of(a.id()), List.of(), 1).andExpect(status().isBadRequest());
        long addon = insert("products", new HashMap<>(Map.of("type", "AI_ADDON", "name", "Lượt", "price_vnd", 1L, "status", "ACTIVE", "ai_quota", 5)));
        setBonus(admin, addon, List.of(a.id()), List.of(), 0).andExpect(status().isBadRequest());
        var student = register(newEmail(), PASSWORD);
        setBonus(student, p, List.of(a.id()), List.of(), 0).andExpect(status().isForbidden());

        setBonus(admin, p, List.of(a.id()), List.of(b.id()), 1).andExpect(status().isOk())
                .andExpect(jsonPath("$.includedCourseIds[0]").value(a.id()))
                .andExpect(jsonPath("$.choiceCourseIds[0]").value(b.id()));
        assertTrue(count("select count(*) from audit_logs where target_type = 'PRODUCT' and target_id = ?", String.valueOf(p)) > 0);
        var list = mvc.perform(get("/api/products")).andReturn().getResponse().getContentAsString();
        for (var item : json.readTree(list)) {
            if (item.get("id").asLong() == p) {
                assertEquals(a.id(), item.at("/included/0/id").asLong());
                assertEquals(b.id(), item.at("/choices/0/id").asLong());
                assertEquals(1, item.get("choiceMax").asInt());
            }
        }
        buy(register(newEmail(), PASSWORD), p);
        setBonus(admin, p, List.of(), List.of(), 0).andExpect(status().isOk()); // gói đã có đơn vẫn sửa được
    }

    @Test
    void choicesAreValidatedSnapshottedAndPartOfOrderIdentity() throws Exception {
        var admin = admin();
        var main = course();
        var inc = course();
        var c1 = course();
        var c2 = course();
        var outside = course();
        long p = product(main, 30);
        setBonus(admin, p, List.of(inc.id()), List.of(c1.id(), c2.id()), 1).andExpect(status().isOk());
        var u = register(newEmail(), PASSWORD);
        String key = UUID.randomUUID().toString();
        for (var bad : List.of(List.of(outside.id()), List.of(inc.id()), List.of(c1.id(), c2.id()), List.of(c1.id(), c1.id()))) {
            order(u, UUID.randomUUID().toString(), List.of(p), Map.of(p, bad)).andExpect(status().isBadRequest());
        }
        order(u, UUID.randomUUID().toString(), List.of(p), Map.of(p + 100_000, List.of(c1.id()))).andExpect(status().isBadRequest());
        accessGrants(u, c2, null);
        order(u, UUID.randomUUID().toString(), List.of(p), Map.of(p, List.of(c2.id()))).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.details.bonusChoices").exists());

        String first = code(u, List.of(p), Map.of());
        String chosen = code(u, List.of(p), Map.of(p, List.of(c1.id())));
        assertTrue(!first.equals(chosen), "lựa chọn khác là đơn khác");
        assertEquals(chosen, code(u, List.of(p), Map.of(p, List.of(c1.id()))));
        order(u, key, List.of(p), Map.of(p, List.of(c1.id()))).andExpect(status().isCreated());
        order(u, key, List.of(p), Map.of()).andExpect(status().is4xxClientError()); // cùng key, khác lựa chọn

        setBonus(admin, p, List.of(outside.id()), List.of(), 0).andExpect(status().isOk());
        send(get("/api/orders/" + chosen), u.accessToken()).andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].bonusCourses.length()").value(2));
        assertTrue(!chosen.equals(code(u, List.of(p), Map.of())), "bản chụp khác là đơn khác");

        pay(chosen, "R-" + UUID.randomUUID());
        assertEquals(1, enrolled(u, inc));
        assertEquals(1, enrolled(u, c1));
        assertEquals(0, enrolled(u, outside));
        assertEquals(expiry(u, main), expiry(u, c1));
        assertEquals(expiry(u, main), expiry(u, inc));
    }

    private void accessGrants(Account u, Course c, Instant until) {
        jdbc.update("insert into user_course_enrollments (user_id, course_id, status, starts_at, expires_at) values (?, ?, 'ACTIVE', CURRENT_TIMESTAMP, ?)",
                u.id(), c.id(), until == null ? null : OffsetDateTime.ofInstant(until, ZoneOffset.UTC));
    }

    @Test
    void repeatedAndConcurrentWebhooksGrantOnce() throws Exception {
        var admin = admin();
        var main = course();
        var b = course();
        long p = product(main, 30);
        setBonus(admin, p, List.of(b.id()), List.of(), 0).andExpect(status().isOk());
        var u = register(newEmail(), PASSWORD);
        String code = code(u, List.of(p), Map.of());
        var pool = Executors.newFixedThreadPool(4);
        try {
            var tasks = new ArrayList<Callable<Void>>();
            for (int i = 0; i < 4; i++) {
                String ref = i < 2 ? "SAME-" + code : "OTHER-" + i + code;
                tasks.add(() -> {
                    pay(code, ref);
                    return null;
                });
            }
            for (var f : pool.invokeAll(tasks)) {
                f.get();
            }
        } finally {
            pool.shutdown();
        }
        var until = expiry(u, b);
        pay(code, "SAME-" + code);
        assertEquals(until, expiry(u, b));
        assertEquals(1, count("select count(*) from enrollment_bonus_grants where user_id = ?", u.id()));
        assertTrue(Duration.between(Instant.now(), until).toDays() <= 30, "không cộng dồn");
    }

    @Test
    void laterExpiryWinsRenewalFollowsAndDirectPurchaseUpgrades() throws Exception {
        var admin = admin();
        var main = course();
        var owned = course();
        var fresh = course();
        long p = product(main, 30);
        setBonus(admin, p, List.of(owned.id(), fresh.id()), List.of(), 0).andExpect(status().isOk());
        var u = register(newEmail(), PASSWORD);
        var far = Instant.now().plus(Duration.ofDays(200));
        accessGrants(u, owned, far);
        var before = expiry(u, owned);
        buy(u, p);
        assertEquals(before, expiry(u, owned));
        start(u, owned.examBank()).andExpect(status().isCreated()); // vẫn là quyền trực tiếp
        var first = expiry(u, fresh);

        setBonus(admin, p, List.of(), List.of(), 0).andExpect(status().isOk());
        buy(u, p); // gói gia hạn không còn kèm: khóa đang mở kèm vẫn gia hạn theo
        assertEquals(expiry(u, main), expiry(u, fresh));
        assertEquals(first.plus(Duration.ofDays(30)), expiry(u, fresh));
        assertEquals(before, expiry(u, owned));

        long own = product(fresh, 10);
        buy(u, own);
        assertEquals(first.plus(Duration.ofDays(40)), expiry(u, fresh));
        start(u, fresh.examBank()).andExpect(status().isCreated());
        assertTrue(overview(u).courses().stream().anyMatch(q -> q.courseId() == fresh.id()));
    }

    @Test
    void expiredDirectRightIsNotRevivedByBonus() throws Exception {
        var admin = admin();
        var main = course();
        var b = course();
        long p = product(main, 30);
        setBonus(admin, p, List.of(b.id()), List.of(), 0).andExpect(status().isOk());
        var u = register(newEmail(), PASSWORD);
        accessGrants(u, b, Instant.now().minus(Duration.ofDays(1)));
        buy(u, p);
        start(u, b.examBank()).andExpect(status().isForbidden()).andExpect(jsonPath("$.error.code").value("exam_requires_purchase"));
        start(u, b.chapterBank()).andExpect(status().isCreated());
    }

    @Test
    void bonusOnlyCourseBlocksExamButAllowsChapterTest() throws Exception {
        var admin = admin();
        var main = course();
        var b = course();
        long p = product(main, 30);
        setBonus(admin, p, List.of(b.id()), List.of(), 0).andExpect(status().isOk());
        var u = register(newEmail(), PASSWORD);
        buy(u, p);
        start(u, b.examBank()).andExpect(status().isForbidden()).andExpect(jsonPath("$.error.code").value("exam_requires_purchase"));
        send(get("/api/banks/" + b.examBank()), u.accessToken()).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("exam_requires_purchase"));
        send(get("/api/courses/" + b.id() + "/exam"), u.accessToken()).andExpect(jsonPath("$.unlocked").value(false))
                .andExpect(jsonPath("$.reason").value("PURCHASE_REQUIRED"));
        start(u, b.chapterBank()).andExpect(status().isCreated());
        start(u, main.examBank()).andExpect(status().isCreated());
        var mine = json.readTree(send(get("/api/me/courses"), u.accessToken()).andReturn().getResponse().getContentAsString());
        for (var row : mine) {
            assertEquals(row.get("courseId").asLong() == b.id(), row.get("bonus").asBoolean());
        }
    }

    @Test
    void walletIsTheLongestMainCourseAndRefundGoesBack() throws Exception {
        var admin = admin();
        var m1 = course();
        var m2 = course();
        var b = course();
        long p1 = product(m1, 30);
        long p2 = product(m2, 60);
        setBonus(admin, p1, List.of(b.id()), List.of(), 0).andExpect(status().isOk());
        setBonus(admin, p2, List.of(b.id()), List.of(), 0).andExpect(status().isOk());
        var u = register(newEmail(), PASSWORD);
        buy(u, p1);
        buy(u, p2);

        var o = overview(u);
        assertTrue(o.courses().stream().noneMatch(q -> q.courseId() == b.id()));
        assertEquals(m2.id(), o.bonusWallets().get(b.id()));
        int full = quota.available(u.id(), b.id());
        long job = charge(u, b);
        assertEquals(m2.id(), walletOf(job));
        assertTrue(quota.available(u.id(), m2.id()) < full);
        assertEquals(1, count("select count(*) from ai_quota_ledger where user_id = ? and course_id = ? and delta < 0", u.id(), m2.id()));
        tx.executeWithoutResult(s -> quota.refund(jobs.findById(job).orElseThrow()));
        assertEquals(full, quota.available(u.id(), m2.id()));

        var same = expiry(u, m2);
        setExpiry(u, m1, same);
        assertEquals(Math.min(m1.id(), m2.id()), walletOf(charge(u, b)));

        jdbc.update("update user_course_enrollments set expires_at = ? where user_id = ? and course_id = ?",
                OffsetDateTime.ofInstant(Instant.now().minus(Duration.ofDays(1)), ZoneOffset.UTC), u.id(), m1.id());
        assertEquals(m2.id(), walletOf(charge(u, b)));
    }

    @Test
    void manualGrantAndActivationLinkOpenNothingButExtendExistingBonus() throws Exception {
        var admin = admin();
        var main = course();
        var b = course();
        long p = product(main, 30);
        setBonus(admin, p, List.of(b.id()), List.of(), 0).andExpect(status().isOk());

        var fresh = register(newEmail(), PASSWORD);
        redeem(admin, fresh, p);
        assertEquals(0, enrolled(fresh, b));
        var provisioned = register(newEmail(), PASSWORD);
        tx.executeWithoutResult(s -> accessGrants.grantUntil(provisioned.id(), main.id(), Instant.now().plus(Duration.ofDays(5)), Instant.now()));
        assertEquals(0, enrolled(provisioned, b));

        var u = register(newEmail(), PASSWORD);
        buy(u, p);
        redeem(admin, u, p);
        assertEquals(expiry(u, main), expiry(u, b));
        var until = Instant.now().plus(Duration.ofDays(300));
        tx.executeWithoutResult(s -> accessGrants.grantUntil(u.id(), main.id(), until, Instant.now()));
        assertEquals(expiry(u, main), expiry(u, b));
        // giáo vụ cấp khóa đang mở kèm tới hạn ngắn hơn: thành quyền trực tiếp, không rút hạn
        var longBonus = expiry(u, b);
        tx.executeWithoutResult(s -> accessGrants.grantUntil(u.id(), b.id(), Instant.now().plus(Duration.ofDays(3)), Instant.now()));
        assertEquals(longBonus, expiry(u, b));
        start(u, b.examBank()).andExpect(status().isCreated());
    }

    private void redeem(Account admin, Account u, long product) throws Exception {
        jdbc.update("update users set email_verified_at = CURRENT_TIMESTAMP where id = ?", u.id());
        var req = MockMvcRequestBuilders.post("/api/admin/activation-links").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("productId", product, "maxUses", 1,
                        "expiresAt", Instant.now().plus(Duration.ofDays(1)).toString(), "note", "t")));
        var body = send(req, admin.accessToken()).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String url = json.readTree(body).get("url").asText();
        send(MockMvcRequestBuilders.post("/api/activation-links/" + url.substring(url.lastIndexOf('/') + 1) + "/redeem"), u.accessToken())
                .andExpect(status().isOk());
    }
}
