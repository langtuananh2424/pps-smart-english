package com.pps.smartenglish.placement;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.placement.service.PlacementGuestCleanupJob;
import com.pps.smartenglish.placement.service.PlacementTimeoutJob;
import com.pps.smartenglish.support.MutableClockConfig;
import com.pps.smartenglish.support.MutableClockConfig.MutableClock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.transaction.support.TransactionTemplate;

/** Tester D-262 đợt 1: quyền theo bản ghi, đồng thời nộp/dọn, hạn mức, tên và ô tìm kiếm có ký tự lạ. */
@Import(MutableClockConfig.class)
class PlacementContactTesterTest extends PlacementFixtures {

    private static final String RESULTS = "/api/admin/placement/results";
    private static final String TOKEN = "X-Placement-Token";

    @Autowired MutableClock clock;
    @Autowired PlacementTimeoutJob timeout;
    @Autowired PlacementGuestCleanupJob cleanup;
    @Autowired TransactionTemplate tx;

    @AfterEach
    void resetClock() {
        clock.reset();
    }

    private static String url(JsonNode started) {
        return PL + "/" + started.get("attemptId").asLong();
    }

    private MockHttpServletRequestBuilder draft(JsonNode started, Object answers) throws Exception {
        return put(url(started) + "/draft").header(TOKEN, started.get("guestToken").asText())
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("answers", answers)));
    }

    private static List<Map<String, Object>> correct(JsonNode started) {
        var q = started.get("questions").get(0);
        for (JsonNode c : q.get("choices")) {
            if (c.get("label").asText().equals("B")) {
                return List.of(Map.of("questionId", q.get("id").asLong(), "answer", Map.of("choiceId", c.get("id").asLong())));
            }
        }
        throw new AssertionError("no choice B");
    }

    /** Lùi giờ bắt đầu cho job dọn; vẫn còn hạn để lưu nháp được. */
    private void startedDaysAgo(long id, int days) {
        jdbc.update("update placement_attempts set started_at = now() - make_interval(days => ?) where id = ?", days, id);
    }

    // ---- Quyền theo bản ghi ----

    @Test
    void foreignBearerNeitherHelpsNorHarmsTheGuestToken() throws Exception {
        long bank = publishedBank();
        var a = startGuest(bank);
        var b = startGuest(bank);
        var student = register(newEmail(), PASSWORD);
        for (String bearer : List.of(student.accessToken(), admin.accessToken())) {
            for (var req : List.of(get(url(a)), MockMvcRequestBuilders.post(url(a) + "/submit"),
                    put(url(a) + "/draft").contentType(MediaType.APPLICATION_JSON).content("{\"answers\":[]}"))) {
                send(req.header(TOKEN, b.get("guestToken").asText()), bearer).andExpect(status().isForbidden());
            }
        }
        send(get(url(a)).header(TOKEN, a.get("guestToken").asText()), student.accessToken()).andExpect(status().isOk());
        assertNull(jdbc.queryForObject("select user_id from placement_attempts where id = ?", Long.class, a.get("attemptId").asLong()),
                "đọc bằng token khi đang đăng nhập không được gắn bài vào tài khoản");
        send(MockMvcRequestBuilders.post(url(a) + "/claim").header(TOKEN, a.get("guestToken").asText()), student.accessToken())
                .andExpect(status().isNotFound());
    }

    @Test
    void responsesToTheGuestNeverRepeatContactOrToken() throws Exception {
        long bank = publishedBank();
        var res = post(PL, Map.of("testId", bank, "fullName", "Khách Riêng", "phone", "0977123123"), newIp()).andExpect(status().isCreated())
                .andExpect(content().string(not(containsString("0977123123"))));
        var a = body(res);
        for (var req : List.of(get(url(a)), MockMvcRequestBuilders.post(url(a) + "/submit"), get(url(a)))) {
            mvc.perform(req.header(TOKEN, a.get("guestToken").asText())).andExpect(status().isOk())
                    .andExpect(content().string(not(containsString("0977123123")))).andExpect(content().string(not(containsString("oken"))))
                    .andExpect(content().string(not(containsString("Khách Riêng"))));
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"STUDENT", "ACCOUNTANT", "EDITOR", "DIRECTOR", "TRAINING_MANAGER", "ASSISTANT", "SUPPORT", "TEACHER", "ADMIN"})
    void resultsFollowTheTwoPermissionsForEveryRole(String role) throws Exception {
        var u = role.equals("STUDENT") ? register(newEmail(), PASSWORD) : withRole(role);
        boolean allowed = List.of("ADMIN", "TEACHER", "SUPPORT", "ASSISTANT", "TRAINING_MANAGER").contains(role); // spec mục 12
        send(get(RESULTS), u.accessToken()).andExpect(status().is(allowed ? 200 : 403));
        send(MockMvcRequestBuilders.delete(RESULTS + "/1"), u.accessToken()).andExpect(status().isForbidden());
    }

    /** Dòng do bản trước V102 ghi (không tên, số): vẫn ở danh sách, chi tiết và đọc lại được bằng token cũ. */
    @Test
    void attemptsWrittenByThePreviousVersionStayReadable() throws Exception {
        long bank = publishedBank();
        String token = body(post(PL, PlacementStartBody.of(bank), newIp())).get("guestToken").asText();
        long last = jdbc.queryForObject("select max(id) from placement_attempts", Long.class);
        String hash = jdbc.queryForObject("select guest_token_hash from placement_attempts where id = ?", String.class, last);
        jdbc.update("delete from placement_attempts where id = ?", last);
        long id = jdbc.queryForObject("insert into placement_attempts (bank_id, guest_token_hash, started_at, time_limit_sec, deadline_at, answers,"
                + " submitted_at, skill_results, overall_band) values (?, ?, now(), 60, now(), '[]', now(),"
                + " '{\"READING\":{\"correct\":1,\"total\":1,\"percent\":100,\"band\":7}}', 7) returning id", Long.class, bank, hash);
        send(get(RESULTS).param("testId", "" + bank), admin.accessToken()).andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].id").value(id)).andExpect(jsonPath("$.data[0].fullName").doesNotExist())
                .andExpect(jsonPath("$.data[0].phoneMasked").doesNotExist()).andExpect(jsonPath("$.data[0].overallBand").value(7.0));
        send(get(RESULTS + "/" + id), admin.accessToken()).andExpect(status().isOk()).andExpect(jsonPath("$.phone").doesNotExist())
                .andExpect(jsonPath("$.skills.READING.band").value(7.0));
        mvc.perform(get(PL + "/" + id).header(TOKEN, token)).andExpect(status().isOk()).andExpect(jsonPath("$.result.overallBand").value(7.0));
    }

    // ---- Tên, tìm kiếm ----

    @Test
    void searchTreatsWildcardsAndQuotesLiterally() throws Exception {
        long bank = publishedBank();
        var names = List.of("Zq 100% An", "Zq a_b An", "Zq O'Neil An", "Zq Hey! An", "Zq <img src=x onerror=alert(1)>");
        for (String name : names) {
            post(PL, Map.of("testId", bank, "fullName", name, "phone", "0912345678"), newIp()).andExpect(status().isCreated());
        }
        String[] queries = {"zq 100%", "zq a_b", "o'neil", "hey!", "<IMG"};
        for (int i = 0; i < queries.length; i++) {
            send(get(RESULTS).param("page", "1").param("testId", "" + bank).param("q", queries[i]), admin.accessToken())
                    .andExpect(jsonPath("$.total").value(1)).andExpect(jsonPath("$.data[0].fullName").value(names.get(i)));
        }
        for (String none : List.of("zq%an", "zq_100", "' or '1'='1", "\\", "!%")) {
            send(get(RESULTS).param("page", "1").param("testId", "" + bank).param("q", none), admin.accessToken())
                    .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(0));
        }
        send(get(RESULTS).param("q", "x\u0000"), admin.accessToken()).andExpect(status().isBadRequest());
        send(get(RESULTS).param("q", "x".repeat(5000)), admin.accessToken()).andExpect(status().isOk());
    }

    /** Tên toàn ký tự không nhìn thấy hiện thành dòng trống; ký tự đảo chiều làm giả nội dung trong màn quản trị. */
    @ParameterizedTest
    @ValueSource(strings = {"\u200b\u200b\u200b", "\u2060\u2060", "An \u202egnp.exe"})
    void invisibleOrBidiNamesAreRejected(String name) throws Exception {
        long bank = publishedBank();
        post(PL, Map.of("testId", bank, "fullName", name, "phone", "0912345678"), newIp()).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.details.fullName").exists());
    }

    @Test
    void nameLengthIsCountedAfterCompositionAndTrim() throws Exception {
        long bank = publishedBank();
        String hundred = java.text.Normalizer.normalize("ệ".repeat(100), java.text.Normalizer.Form.NFD);
        for (String ok : List.of("An", hundred, " " + "x".repeat(100) + " ")) {
            post(PL, Map.of("testId", bank, "fullName", ok, "phone", "0912345678"), newIp()).andExpect(status().isCreated());
        }
        for (String bad : List.of("A", "\u00a0A\u3000", "ệ".repeat(101))) {
            post(PL, Map.of("testId", bank, "fullName", bad, "phone", "0912345678"), newIp()).andExpect(status().isBadRequest());
        }
    }

    // ---- Hạn mức ----

    @Test
    void networkQuotaBlocksOnlyGuestsOfThatNetworkAndStillReportsFieldErrors() throws Exception {
        long bank = publishedBank();
        String ip = newIp();
        for (int i = 0; i < 100; i++) {
            post(PL, PlacementStartBody.of(bank), ip).andExpect(status().isCreated());
        }
        post(PL, PlacementStartBody.of(bank), ip).andExpect(status().isTooManyRequests());
        post(PL, Map.of("testId", bank, "fullName", "An", "phone", "1"), ip).andExpect(status().isBadRequest());
        post(PL, PlacementStartBody.of(bank), newIp()).andExpect(status().isCreated());
        send(MockMvcRequestBuilders.post(PL).header("X-Real-IP", ip).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(PlacementStartBody.of(bank))), register(newEmail(), PASSWORD).accessToken())
                .andExpect(status().isCreated());
    }

    // ---- Đồng thời ----

    private List<Object> together(List<Callable<Object>> calls) throws Exception {
        var pool = Executors.newFixedThreadPool(calls.size());
        var gate = new CountDownLatch(1);
        try {
            var futures = calls.stream().map(c -> pool.submit(() -> {
                gate.await();
                return c.call();
            })).toList();
            gate.countDown();
            var out = new ArrayList<>();
            for (var f : futures) {
                out.add(f.get(30, TimeUnit.SECONDS));
            }
            return out;
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void overdueSubmitStateAndJobAtOnceSettleOnOneResult() throws Exception {
        long bank = publishedBank();
        for (int round = 0; round < 8; round++) {
            clock.reset();
            var a = startGuest(bank);
            long id = a.get("attemptId").asLong();
            String token = a.get("guestToken").asText();
            mvc.perform(draft(a, correct(a))).andExpect(status().isOk());
            clock.set(Instant.now().plusSeconds(1800 + 31));
            var codes = together(List.of(
                    () -> mvc.perform(MockMvcRequestBuilders.post(url(a) + "/submit").header(TOKEN, token).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"answers\":[]}")).andReturn().getResponse().getStatus(),
                    () -> mvc.perform(get(url(a)).header(TOKEN, token)).andReturn().getResponse().getStatus(),
                    () -> mvc.perform(get(url(a)).header(TOKEN, token)).andReturn().getResponse().getStatus(),
                    () -> timeout.tick()));
            assertEquals(true, List.of(200, 409).contains(codes.get(0)), "submit " + codes);
            assertEquals(200, codes.get(1));
            assertEquals(200, codes.get(2));
            // Quá hạn: chấm theo nháp, không theo mảng rỗng gửi muộn.
            mvc.perform(get(url(a)).header(TOKEN, token)).andExpect(jsonPath("$.result.skills.READING.correct").value(1.0))
                    .andExpect(jsonPath("$.result.overallBand").value(7.0));
            assertEquals(1, count("select count(*) from placement_attempts where id = ? and jsonb_array_length(answers) = 1", id));
        }
    }

    @Test
    void draftCommittedWhileCleanupWaitsKeepsTheAttempt() throws Exception {
        long bank = publishedBank();
        var a = startGuest(bank);
        long id = a.get("attemptId").asLong();
        startedDaysAgo(id, 4);
        var locked = new CountDownLatch(1);
        var pool = Executors.newFixedThreadPool(2);
        try {
            var saving = pool.submit(() -> tx.execute(s -> {
                jdbc.update("update placement_attempts set draft_answers = cast('[{\"questionId\":1}]' as jsonb) where id = ?", id);
                locked.countDown();
                long until = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
                // giữ khóa tới khi lệnh xóa thật sự đang chờ
                while (count("select count(*) from pg_locks where not granted") == 0) {
                    if (System.nanoTime() > until) {
                        throw new AssertionError("cleanup never waited for the row");
                    }
                }
                return null;
            }));
            locked.await(5, TimeUnit.SECONDS);
            var job = pool.submit(cleanup::tick);
            saving.get(20, TimeUnit.SECONDS);
            job.get(20, TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }
        assertEquals(1, count("select count(*) from placement_attempts where id = ?", id));
    }

    @Test
    void draftAndCleanupAtOnceNeverLoseASavedDraft() throws Exception {
        long bank = publishedBank();
        for (int round = 0; round < 8; round++) {
            var a = startGuest(bank);
            long id = a.get("attemptId").asLong();
            startedDaysAgo(id, 4);
            var request = draft(a, correct(a));
            var out = together(List.of(() -> mvc.perform(request).andReturn().getResponse().getStatus(), () -> cleanup.tick()));
            long rows = count("select count(*) from placement_attempts where id = ?", id);
            assertEquals(rows == 1 ? 200 : 404, out.get(0), "row left: " + rows);
        }
    }
}
