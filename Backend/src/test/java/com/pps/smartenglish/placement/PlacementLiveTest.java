package com.pps.smartenglish.placement;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.placement.service.PlacementGuestCleanupJob;
import com.pps.smartenglish.placement.service.PlacementTimeoutJob;
import com.pps.smartenglish.support.MutableClockConfig;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** FR-TEST-01/02, D-262 đợt 2: link, ca, mã dự thi, phần Viết phía người làm bài (đặc tả 15.3, 15.4, 15.7). */
@Import(MutableClockConfig.class)
class PlacementLiveTest extends PlacementLiveFixtures {

    @Autowired PlacementTimeoutJob timeoutJob;
    @Autowired PlacementGuestCleanupJob cleanupJob;

    private void assertNoWriting(JsonNode response) {
        String raw = response.toString();
        assertFalse(raw.contains(SECRET_PROMPT), raw);
        assertFalse(raw.contains(SECRET_PASSAGE), raw);
    }

    @Test
    void defaultPathNeverShowsOrAcceptsWriting() throws Exception {
        var bank = writingBank();
        var tests = body(mvc.perform(get("/api/placement/tests").header("X-Real-IP", newIp())).andExpect(status().isOk()));
        assertEquals(1, tests.get(0).get("questionCount").asInt());
        assertFalse(tests.get(0).get("questionsBySkill").has("WRITING"));
        var started = body(post(PL, startBody(bank.bank(), null), newIp()).andExpect(status().isCreated()));
        assertNoWriting(started);
        assertEquals(1, started.get("questions").size());
        assertEquals(0, started.get("groups").size());
        assertFalse(started.get("live").asBoolean());
        var t = new Taker(started.get("attemptId").asLong(), started.get("guestToken").asText(), null);
        var sneaky = Map.of("answers", List.of(Map.of("questionId", bank.writing(), "answer", Map.of("text", "x"))));
        as(t, put(url(t, "/draft")), sneaky).andExpect(status().isBadRequest());
        as(t, MockMvcRequestBuilders.post(url(t, "/submit")), sneaky).andExpect(status().isBadRequest());
        submitAuto(t, bank);
        var state = state(t);
        assertNoWriting(state);
        assertFalse(state.has("live"));
        assertEquals(7.0, state.at("/result/overallBand").asDouble());
        assertEquals(0, state.at("/result/pendingSkills").size());
        startWriting(t).andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("placement_writing_closed"));
        as(t, get(url(t, "/sessions")), null).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        choose(t, soonSession(2)).andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("placement_session_locked"));
        // link sai không rơi về đường mặc định
        post(PL, startBody(bank.bank(), "sai"), newIp()).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("placement_link_invalid"));
        post(PL, startBody(bank.bank(), ""), newIp()).andExpect(status().isNotFound());
    }

    @Test
    void linkFlowFromResolveToBandWithoutLeakingBeforeStart() throws Exception {
        var bank = writingBank();
        var link = link(bank.bank(), null);
        var resolved = body(post("/api/placement/links/resolve", Map.of("token", link.token()), newIp()).andExpect(status().isOk()));
        assertNoWriting(resolved);
        assertEquals(1, resolved.get("questionCount").asInt());
        assertEquals(1, resolved.at("/questionsBySkill/WRITING").asInt());
        assertEquals(3600, resolved.get("writingTimeLimitSec").asInt());
        var started = body(post(PL, startBody(bank.bank(), link.token()), newIp()).andExpect(status().isCreated()));
        assertNoWriting(started);
        assertTrue(started.get("live").asBoolean());
        var t = new Taker(started.get("attemptId").asLong(), started.get("guestToken").asText(), null);
        assertEquals("AUTO", stage(t));
        startWriting(t).andExpect(status().isConflict());
        submitAuto(t, bank);
        var state = state(t);
        assertNoWriting(state);
        assertEquals("CHOOSE_SESSION", state.at("/live/stage").asText());
        assertTrue(state.at("/live/code").asText().matches("[2-9A-HJKMNP-TV-Z]{8}"), state.toString());
        assertTrue(state.at("/result/overallBand").isNull());
        assertEquals("WRITING", state.at("/result/pendingSkills/0").asText());
        assertEquals(10, state.at("/live/refreshSec").asInt());

        long session = soonSession(10);
        as(t, get(url(t, "/sessions")), null).andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id==" + session + ")].seatsLeft").value(10));
        choose(t, session).andExpect(status().isOk()).andExpect(jsonPath("$.live.stage").value("WAITING"))
                .andExpect(jsonPath("$.live.session.id").value(session));
        startWriting(t).andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("placement_writing_closed"));
        assertNoWriting(state(t));

        clock.set(Instant.now().plusSeconds(301));
        assertEquals("READY", stage(t));
        choose(t, soonSession(10)).andExpect(status().isConflict());
        var writing = body(startWriting(t).andExpect(status().isOk()));
        assertEquals(bank.writing(), writing.at("/questions/0/id").asLong());
        assertEquals(1, writing.get("questions").size());
        assertEquals(1, writing.get("groups").size());
        assertTrue(writing.toString().contains(SECRET_PASSAGE));
        assertEquals(3600, writing.get("timeLimitSec").asInt());
        as(t, put(url(t, "/writing/draft")), texts(bank, "nháp")).andExpect(status().isOk());
        as(t, put(url(t, "/writing/draft")), Map.of("answers", List.of(Map.of("questionId", bank.reading(), "text", "x"))))
                .andExpect(status().isBadRequest());
        as(t, put(url(t, "/writing/draft")), texts(bank, "a".repeat(20001))).andExpect(status().isBadRequest());
        clock.set(Instant.now().plusSeconds(400));
        var again = body(startWriting(t).andExpect(status().isOk()));
        assertEquals(writing.get("deadlineAt"), again.get("deadlineAt"));
        assertEquals("nháp", again.at("/draft/0/text").asText());
        as(t, MockMvcRequestBuilders.post(url(t, "/writing/submit")), null).andExpect(status().isOk()).andExpect(jsonPath("$.live.stage").value("GRADING"))
                .andExpect(jsonPath("$.result.overallBand").value(nullValue()));
        as(t, put(url(t, "/writing/draft")), texts(bank, "muộn")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("attempt_already_submitted"));
        clock.reset();
        assertEquals("nháp", jdbc.queryForObject("select writing_answers -> 0 ->> 'text' from placement_attempts where id = ?",
                String.class, t.id()));

        String grading = ADMIN + "/grading/" + t.id();
        asAdmin(MockMvcRequestBuilders.post(grading + "/claim"), null).andExpect(status().isOk());
        asAdmin(put(grading + "/writing"), Map.of("band", 6.0, "comment", "Khá")).andExpect(status().isOk());
        var done = state(t);
        assertEquals("DONE", done.at("/live/stage").asText());
        assertEquals(6.5, done.at("/result/overallBand").asDouble());
        assertEquals(6.0, done.at("/result/manualSkills/WRITING/band").asDouble());
        assertEquals("Khá", done.at("/result/manualSkills/WRITING/comment").asText());
        assertEquals(0, done.at("/result/pendingSkills").size());
        // sửa điểm tính lại band tổng và giữ giá trị cũ trong nhật ký
        asAdmin(put(grading + "/writing"), Map.of("band", 5.0)).andExpect(status().isOk());
        assertEquals(6.0, state(t).at("/result/overallBand").asDouble());
        var log = jdbc.queryForMap("select before_value::text b, after_value::text a from audit_logs where action = 'PLACEMENT_GRADE'"
                + " and target_id = ? order by id desc limit 1", String.valueOf(t.id()));
        assertTrue(log.get("b").toString().contains("Khá") && log.get("b").toString().contains("\"band\": 6"), log.toString());
        assertTrue(log.get("a").toString().contains("\"band\": 5"), log.toString());
        assertEquals(0, count("select count(*) from audit_logs where concat(before_value::text, after_value::text) like '%0912345678%'"));
    }

    @Test
    void stagesFollowSessionChanges() throws Exception {
        var bank = writingBank();
        var link = link(bank.bank(), 0);
        var t = guest(bank.bank(), link.token());
        submitAuto(t, bank);
        long first = soonSession(5);
        long second = soonSession(5);
        choose(t, first).andExpect(status().isOk());
        choose(t, second).andExpect(status().isOk()).andExpect(jsonPath("$.live.session.id").value(second));
        choose(t, 999_999_999L).andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("placement_session_unavailable"));
        // hủy trước khi viết
        asAdmin(MockMvcRequestBuilders.post(ADMIN + "/sessions/" + second + "/cancel"), null).andExpect(status().isOk());
        assertEquals("CHOOSE_SESSION", stage(t));
        assertEquals("CANCELLED", state(t).at("/live/sessionIssue").asText());
        choose(t, second).andExpect(status().isConflict());
        choose(t, first).andExpect(status().isOk());
        // lỡ hạn vào
        clock.set(Instant.now().plusSeconds(1000));
        assertEquals("CHOOSE_SESSION", stage(t));
        assertEquals("MISSED", state(t).at("/live/sessionIssue").asText());
        startWriting(t).andExpect(status().isConflict());
        long later = session(Instant.now().plusSeconds(2000), Instant.now().plusSeconds(3000), 5);
        choose(t, later).andExpect(status().isOk()).andExpect(jsonPath("$.live.stage").value("WAITING"));
        // hủy trong lúc viết: vẫn làm hết
        clock.set(Instant.now().plusSeconds(2001));
        startWriting(t).andExpect(status().isOk());
        jdbc.update("update placement_sessions set status = 'CANCELLED' where id = ?", later);
        assertEquals("WRITING", stage(t));
        startWriting(t).andExpect(status().isOk());
        as(t, put(url(t, "/writing/draft")), texts(bank, "vẫn viết")).andExpect(status().isOk());
    }

    @Test
    void overdueWritingIsSubmittedFromDraftByJobOrOnRead() throws Exception {
        var bank = writingBank();
        var link = link(bank.bank(), 0);
        var viaJob = guest(bank.bank(), link.token());
        var viaRead = guest(bank.bank(), link.token());
        long session = soonSession(5);
        for (var t : List.of(viaJob, viaRead)) {
            submitAuto(t, bank);
            choose(t, session).andExpect(status().isOk());
        }
        clock.set(Instant.now().plusSeconds(301));
        for (var t : List.of(viaJob, viaRead)) {
            startWriting(t).andExpect(status().isOk());
            as(t, put(url(t, "/writing/draft")), texts(bank, "nháp")).andExpect(status().isOk());
        }
        clock.set(Instant.now().plusSeconds(301 + 3600 + 31));
        assertEquals("GRADING", stage(viaRead));
        startWriting(viaJob).andExpect(status().isConflict());
        as(viaJob, put(url(viaJob, "/writing/draft")), texts(bank, "muộn")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("attempt_time_up"));
        timeoutJob.tick();
        assertEquals(2, count("select count(*) from placement_attempts where id in (?, ?) and writing_answers -> 0 ->> 'text' = 'nháp'",
                viaJob.id(), viaRead.id()));
        assertEquals(2, count("select count(*) from placement_manual_grades where attempt_id in (?, ?)", viaJob.id(), viaRead.id()));
    }

    /** Người soạn gỡ câu Viết trong lúc khách đang thi: bài đã viết vẫn lưu, nộp được và tới tay giáo viên. */
    @Test
    void removingTheQuestionDuringTheExamDoesNotLoseTheEssay() throws Exception {
        var bank = writingBank();
        var t = guest(bank.bank(), link(bank.bank(), null).token());
        submitAuto(t, bank);
        choose(t, soonSession(5)).andExpect(status().isOk());
        clock.set(Instant.now().plusSeconds(301));
        startWriting(t).andExpect(status().isOk());
        asAdmin(MockMvcRequestBuilders.delete("/api/admin/cms/questions/" + bank.writing()), null)
                .andExpect(status().is2xxSuccessful());
        as(t, put(url(t, "/writing/draft")), texts(bank, "bản nháp")).andExpect(status().isOk());
        as(t, MockMvcRequestBuilders.post(url(t, "/writing/submit")), texts(bank, "bài hoàn chỉnh")).andExpect(status().isOk());
        asAdmin(get(ADMIN + "/grading/" + t.id()), null).andExpect(status().isOk())
                .andExpect(jsonPath("$.writing.questions[0].text").value("bài hoàn chỉnh"));
    }

    @Test
    void writingSubmitRacingAutoSubmitCountsOnce() throws Exception {
        var bank = writingBank();
        var t = guest(bank.bank(), link(bank.bank(), null).token());
        submitAuto(t, bank);
        choose(t, soonSession(5)).andExpect(status().isOk());
        clock.set(Instant.now().plusSeconds(301));
        startWriting(t).andExpect(status().isOk());
        as(t, put(url(t, "/writing/draft")), texts(bank, "nháp")).andExpect(status().isOk());
        clock.set(Instant.now().plusSeconds(301 + 3600 + 31));
        Callable<Integer> submit = () -> code(as(t, MockMvcRequestBuilders.post(url(t, "/writing/submit")), texts(bank, "sau giờ")));
        Callable<Integer> job = () -> {
            timeoutJob.tick();
            return 0;
        };
        var codes = parallel(List.of(submit, job, submit));
        assertTrue(codes.stream().filter(c -> c == 200).count() <= 1, codes.toString());
        assertEquals("nháp", jdbc.queryForObject("select writing_answers -> 0 ->> 'text' from placement_attempts where id = ?",
                String.class, t.id()));
        assertEquals(1, count("select count(*) from placement_manual_grades where attempt_id = ?", t.id()));
    }

    @Test
    void lastLinkUseGoesToExactlyOne() throws Exception {
        var bank = writingBank();
        var link = link(bank.bank(), 1);
        var calls = new ArrayList<Callable<Integer>>();
        for (int i = 0; i < 6; i++) {
            calls.add(() -> code(post(PL, startBody(bank.bank(), link.token()), newIp())));
        }
        var codes = parallel(calls);
        assertEquals(1, codes.stream().filter(c -> c == 201).count(), codes.toString());
        assertEquals(5, codes.stream().filter(c -> c == 404).count(), codes.toString());
        assertEquals(1, count("select used_count from placement_links where id = ?", link.id()));
        assertEquals(1, count("select count(*) from placement_attempts where link_id = ?", link.id()));
    }

    @Test
    void linkLimitsExpiryAndRevocation() throws Exception {
        var bank = writingBank();
        var open = link(bank.bank(), 0);
        guest(bank.bank(), open.token());
        var started = guest(bank.bank(), open.token());
        assertEquals(2, count("select used_count from placement_links where id = ?", open.id()));
        // nhập sai hoặc sai đề không trừ lượt
        post(PL, Map.of("testId", bank.bank(), "fullName", "A", "phone", "1", "linkToken", open.token()), newIp())
                .andExpect(status().isBadRequest());
        post(PL, startBody(bank.bank() + 1000, open.token()), newIp()).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("placement_link_invalid"));
        assertEquals(2, count("select used_count from placement_links where id = ?", open.id()));
        asAdmin(MockMvcRequestBuilders.post(ADMIN + "/links/" + open.id() + "/revoke"), null).andExpect(status().isOk());
        var expired = link(bank.bank(), null);
        jdbc.update("update placement_links set expires_at = now() - interval '1 second' where id = ?", expired.id());
        for (var dead : List.of(open, expired)) {
            post(PL, startBody(bank.bank(), dead.token()), newIp()).andExpect(status().isNotFound());
            post("/api/placement/links/resolve", Map.of("token", dead.token()), newIp()).andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.error.code").value("placement_link_invalid"));
        }
        submitAuto(started, bank); // lượt đã bắt đầu vẫn làm tiếp
    }

    @Test
    void guestCannotTouchAnotherAttempt() throws Exception {
        var bank = writingBank();
        var link = link(bank.bank(), 0);
        var mine = guest(bank.bank(), link.token());
        var other = guest(bank.bank(), link.token());
        var forged = new Taker(other.id(), mine.token(), null);
        as(forged, get(url(forged, "")), null).andExpect(status().isForbidden());
        as(forged, get(url(forged, "/sessions")), null).andExpect(status().isForbidden());
        choose(forged, soonSession(2)).andExpect(status().isForbidden());
        startWriting(forged).andExpect(status().isForbidden());
        as(forged, put(url(forged, "/writing/draft")), texts(bank, "x")).andExpect(status().isForbidden());
        as(forged, MockMvcRequestBuilders.post(url(forged, "/writing/submit")), null).andExpect(status().isForbidden());
    }

    @Test
    void lastSeatGoesToExactlyOneAndCapacityNeverDropsBelowBooked() throws Exception {
        var bank = writingBank();
        var link = link(bank.bank(), 0);
        var takers = new ArrayList<Taker>();
        for (int i = 0; i < 5; i++) {
            var t = guest(bank.bank(), link.token());
            submitAuto(t, bank);
            takers.add(t);
        }
        long session = soonSession(1);
        var calls = new ArrayList<Callable<Integer>>();
        takers.forEach(t -> calls.add(() -> code(choose(t, session))));
        var codes = parallel(calls);
        assertEquals(1, codes.stream().filter(c -> c == 200).count(), codes.toString());
        assertEquals(1, count("select count(*) from placement_attempts where session_id = ?", session));

        for (int round = 0; round < 4; round++) {
            var starts = Instant.now().plusSeconds(300);
            var until = Instant.now().plusSeconds(900);
            long pair = session(starts, until, 2);
            choose(takers.get(0), pair).andExpect(status().isOk());
            var shrink = Map.of("startsAt", starts.toString(), "entryUntil", until.toString(), "capacity", 1);
            var other = takers.get(1 + round);
            parallel(List.of(() -> code(asAdmin(put(ADMIN + "/sessions/" + pair), shrink)), () -> code(choose(other, pair))));
            assertTrue(count("select count(*) from placement_attempts where session_id = ?", pair)
                    <= count("select capacity from placement_sessions where id = ?", pair));
        }
    }

    @Test
    void resumeRotatesTokenAndBlocksGuessing() throws Exception {
        var bank = writingBank();
        var t = guest(bank.bank(), link(bank.bank(), null).token());
        submitAuto(t, bank);
        String code = state(t).at("/live/code").asText();
        String ip = newIp();
        var typed = code.substring(0, 4).toLowerCase() + " - " + code.substring(4);
        var resumed = body(post("/api/placement/resume", Map.of("phone", "+84 912 345 678", "code", typed), ip)
                .andExpect(status().isOk()));
        assertEquals(t.id(), resumed.get("attemptId").asLong());
        assertNotEquals(t.token(), resumed.get("guestToken").asText());
        as(t, get(url(t, "")), null).andExpect(status().isForbidden()).andExpect(jsonPath("$.error.code").value("placement_token_invalid"));
        assertEquals("CHOOSE_SESSION", stage(new Taker(t.id(), resumed.get("guestToken").asText(), null)));
        for (var wrong : List.of(Map.of("phone", "0912345678", "code", "22222222"), Map.of("phone", "0987654321", "code", code))) {
            post("/api/placement/resume", wrong, newIp()).andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.error.code").value("placement_code_invalid"));
        }
        var guess = Map.of("phone", "0912345678", "code", "22222222");
        for (int i = 0; i < 9; i++) {
            post("/api/placement/resume", guess, ip).andExpect(status().isNotFound());
        }
        post("/api/placement/resume", Map.of("phone", "0912345678", "code", code), ip).andExpect(status().isOk()); // đúng thì xóa đếm
        for (int i = 0; i < 10; i++) {
            post("/api/placement/resume", guess, ip).andExpect(status().isNotFound());
        }
        post("/api/placement/resume", Map.of("phone", "0912345678", "code", code), ip).andExpect(status().isTooManyRequests());
    }

    @Test
    void learnerLinkAttemptsDoNotCountAsRetakesAndPendingBandIsNotUsed() throws Exception {
        var bank = writingBank();
        jdbc.update("update placement_config set max_retakes = 0");
        jdbc.update("update courses set band_from = null, band_to = null");
        var u = register(newEmail(), PASSWORD);
        var account = login(u.email(), PASSWORD);
        var link = link(bank.bank(), 0);

        send(get("/api/placement/my-live"), account.accessToken()).andExpect(status().isOk())
                .andExpect(jsonPath("$.attemptId").value(nullValue()));
        mvc.perform(get("/api/placement/my-live")).andExpect(status().isUnauthorized());
        var plain = learner(account, bank, null);
        var linked = learner(account, bank, link.token());
        assertNotEquals(plain.id(), linked.id()); // lượt dở của hai đường không lẫn nhau
        assertEquals(linked.id(), learner(account, bank, link.token()).id());
        assertEquals(plain.id(), learner(account, bank, null).id());
        assertEquals(1, count("select used_count from placement_links where id = ?", link.id()));
        submitAuto(linked, bank);
        send(get("/api/placement/my-live"), account.accessToken()).andExpect(jsonPath("$.attemptId").value(linked.id()));
        send(get("/api/me/recommendation"), account.accessToken()).andExpect(jsonPath("$.reason").value("NO_PLACEMENT"));
        submitAuto(plain, bank); // lượt qua link không chiếm số lần làm
        send(MockMvcRequestBuilders.post(PL).contentType("application/json")
                .content(json.writeValueAsString(startBody(bank.bank(), null))), account.accessToken())
                .andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("placement_retakes_exhausted"));
        send(get("/api/me/placement"), account.accessToken()).andExpect(status().isOk())
                .andExpect(content().string(not(containsString(SECRET_PROMPT))));
        // vào bằng mã bài của tài khoản: phải đăng nhập
        String code = state(linked).at("/live/code").asText();
        post("/api/placement/resume", Map.of("phone", "0912345678", "code", code), newIp()).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("placement_login_required"));
    }

    private Taker learner(Account a, Writing bank, String linkToken) throws Exception {
        var started = body(send(MockMvcRequestBuilders.post(PL).contentType("application/json")
                .content(json.writeValueAsString(startBody(bank.bank(), linkToken))), a.accessToken()).andExpect(status().isCreated()));
        return new Taker(started.get("attemptId").asLong(), null, a.accessToken());
    }

    @Test
    void cleanupKeepsAttemptsHoldingASeat() throws Exception {
        var bank = writingBank();
        var link = link(bank.bank(), 0);
        var seated = guest(bank.bank(), link.token());
        var empty = guest(bank.bank(), link.token());
        for (var t : List.of(seated, empty)) {
            as(t, MockMvcRequestBuilders.post(url(t, "/submit")), null).andExpect(status().isOk());
        }
        choose(seated, soonSession(2)).andExpect(status().isOk());
        clock.set(Instant.now().plus(Duration.ofDays(4)));
        cleanupJob.tick();
        assertEquals(1, count("select count(*) from placement_attempts where id = ?", seated.id()));
        assertEquals(0, count("select count(*) from placement_attempts where id = ?", empty.id()));
    }
}
