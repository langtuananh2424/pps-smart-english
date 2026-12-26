package com.pps.smartenglish.placement;

import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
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

/** FR-TEST-01/02, D-263: làm bài qua ca thi theo từng phần (đặc tả 17.2–17.5, 17.7). */
@Import(MutableClockConfig.class)
class PlacementLiveTest extends PlacementLiveFixtures {

    @Autowired PlacementTimeoutJob timeoutJob;
    @Autowired PlacementGuestCleanupJob cleanupJob;

    private static void assertHidden(JsonNode response, String... secrets) {
        String raw = response.toString();
        for (String secret : secrets) {
            assertFalse(raw.contains(secret), raw);
        }
    }

    private static List<String> skills(JsonNode steps) {
        var out = new ArrayList<String>();
        steps.forEach(s -> out.add(s.get("skill").asText()));
        return out;
    }

    private Object submittedAt(Taker t) {
        return jdbc.queryForMap("select submitted_at from placement_attempts where id = ?", t.id()).get("submitted_at");
    }

    @Test
    void fullRunInDefaultOrderNeverLeaksLaterParts() throws Exception {
        var e = fullBank();
        var link = session(e.bank(), Map.of("roomUrl", ROOM));
        var resolved = body(post("/api/placement/links/resolve", Map.of("token", link.token()), newIp()).andExpect(status().isOk()));
        assertHidden(resolved, SECRET_PROMPT, SECRET_PASSAGE, SPEAK_PROMPT, SPEAK_PASSAGE, LISTEN_PROMPT, ROOM);
        assertEquals("Ca thử", resolved.get("sessionName").asText());
        assertEquals(List.of("SPEAKING", "LISTENING", "READING", "WRITING"), skills(resolved.get("steps")));
        assertTrue(resolved.at("/steps/0/timeLimitSec").isNull());
        assertEquals(1800, resolved.at("/steps/1/timeLimitSec").asInt());
        assertEquals(3600, resolved.at("/steps/2/timeLimitSec").asInt());
        assertEquals(3600, resolved.at("/steps/3/timeLimitSec").asInt());
        assertEquals(1, resolved.at("/steps/0/questionCount").asInt());

        var started = body(post(PL, startBody(e.bank(), link.token()), newIp()).andExpect(status().isCreated()));
        assertEquals(java.util.Set.of("attemptId", "guestToken", "live"), keys(started));
        assertTrue(started.get("live").asBoolean());
        var t = new Taker(started.get("attemptId").asLong(), started.get("guestToken").asText(), null);

        var first = state(t);
        assertEquals("IN_PROGRESS", first.get("status").asText());
        assertEquals("SPEAKING", first.at("/live/stage").asText());
        assertEquals(ROOM, first.at("/live/speaking/roomUrl").asText());
        assertTrue(first.at("/live/canDefer").asBoolean());
        assertTrue(first.at("/live/code").asText().matches("[2-9A-HJKMNP-TV-Z]{8}"), first.toString());
        assertEquals(10, first.at("/live/refreshSec").asInt());
        assertTrue(first.at("/live/remainingSec").isNull());
        assertFalse(first.has("result"));
        var paper = body(speakingPaper(t).andExpect(status().isOk()));
        assertTrue(paper.toString().contains(SPEAK_PASSAGE));
        assertHidden(paper, SECRET_PROMPT, SECRET_PASSAGE, LISTEN_PROMPT);
        for (String skill : List.of("LISTENING", "READING", "WRITING", "SPEAKING", "XYZ")) {
            start(t, skill).andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("placement_step_closed"));
        }

        finishSpeaking(t).andExpect(status().isOk()).andExpect(jsonPath("$.live.stage").value("READY"))
                .andExpect(jsonPath("$.live.speaking.roomUrl").value(ROOM)); // bấm nhầm vẫn mở lại được phòng
        finishSpeaking(t).andExpect(status().isOk());
        speakingPaper(t).andExpect(status().isOk());

        var listening = body(start(t, "LISTENING").andExpect(status().isOk()));
        assertEquals(1, listening.get("questions").size());
        assertEquals(e.listening(), listening.at("/questions/0/id").asLong());
        assertHidden(listening, SECRET_PROMPT, SECRET_PASSAGE, "isCorrect");
        assertEquals(1800, listening.get("timeLimitSec").asInt());
        assertEquals(0, listening.get("draft").size());
        assertEquals("RUNNING", stage(t));
        draft(t, "LISTENING", right(e.reading())).andExpect(status().isBadRequest()); // câu của phần khác
        draft(t, "LISTENING", right(e.listening())).andExpect(status().isOk());
        var again = body(start(t, "LISTENING").andExpect(status().isOk()));
        assertEquals(listening.get("deadlineAt"), again.get("deadlineAt"));
        assertEquals(e.listening(), again.at("/draft/0/questionId").asLong());
        assertTrue(again.at("/draft/0/answer/choiceId").isNumber());
        submit(t, "LISTENING", null).andExpect(status().isOk()).andExpect(jsonPath("$.live.stage").value("READY"))
                .andExpect(jsonPath("$.result.skills.LISTENING.band").value(7.0))
                .andExpect(jsonPath("$.result.overallBand").value(nullValue()));
        for (var call : List.of(start(t, "LISTENING"), submit(t, "LISTENING", null), draft(t, "LISTENING", right(e.listening())),
                submit(t, "WRITING", null), draft(t, "READING", right(e.reading())))) {
            call.andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("placement_step_closed"));
        }
        assertHidden(state(t), SECRET_PROMPT, SECRET_PASSAGE);

        start(t, "READING").andExpect(status().isOk());
        submit(t, "READING", Map.of("answers", List.of())).andExpect(status().isOk())
                .andExpect(jsonPath("$.result.skills.READING.band").value(3.0));
        assertEquals(null, submittedAt(t));
        var writing = body(start(t, "WRITING").andExpect(status().isOk()));
        assertTrue(writing.toString().contains(SECRET_PASSAGE));
        assertHidden(writing, SPEAK_PROMPT, LISTEN_PROMPT);
        draft(t, "WRITING", texts(e, "a".repeat(20001))).andExpect(status().isBadRequest());
        draft(t, "WRITING", right(e.reading())).andExpect(status().isBadRequest());
        submit(t, "WRITING", texts(e, "bài")).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("SUBMITTED"))
                .andExpect(jsonPath("$.live.stage").value("GRADING"))
                .andExpect(jsonPath("$.result.pendingSkills[0]").value("WRITING"))
                .andExpect(jsonPath("$.result.pendingSkills[1]").value("SPEAKING"));
        assertTrue(submittedAt(t) != null);

        grade(t, "WRITING", 6.0);
        assertEquals("GRADING", stage(t));
        grade(t, "SPEAKING", 5.0);
        var done = state(t);
        assertEquals("DONE", done.at("/live/stage").asText());
        assertEquals(5.5, done.at("/result/overallBand").asDouble()); // (7 + 3 + 6 + 5) / 4 = 5.25 lên 5.5
        assertTrue(done.at("/live/speaking").isNull());
        assertEquals("DONE", done.at("/live/steps/3/status").asText());
    }

    private static java.util.Set<String> keys(JsonNode node) {
        var out = new java.util.HashSet<String>();
        node.fieldNames().forEachRemaining(out::add);
        return out;
    }

    @Test
    void customOrderIsSnapshottedAtStart() throws Exception {
        var e = fullBank();
        asAdmin(patch(CMS + "/banks/" + e.bank()), Map.of("writingTimeLimitSec", 120, "skillTimeLimits", Map.of("READING", 90)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.skillTimeLimits.READING").value(90));
        var link = session(e.bank(), Map.of("maxUses", 0, "skillOrder", List.of("WRITING", "READING")));
        var t = guest(e.bank(), link.token());
        // kỹ năng không có trong thứ tự thì xếp sau cùng
        var order = List.of("WRITING", "READING", "LISTENING", "SPEAKING");
        assertEquals(order, skills(state(t).at("/live/steps")));
        asAdmin(put(ADMIN + "/sessions/" + link.id()), Map.of("name", "Đổi", "skillOrder", List.of("SPEAKING"))).andExpect(status().isOk());
        asAdmin(patch(CMS + "/banks/" + e.bank()), Map.of("writingTimeLimitSec", 999, "skillTimeLimits", Map.of("READING", 999)))
                .andExpect(status().isOk());
        assertEquals(order, skills(state(t).at("/live/steps")));
        assertEquals(120, state(t).at("/live/steps/0/timeLimitSec").asInt());
        assertEquals(90, state(t).at("/live/steps/1/timeLimitSec").asInt());
        start(t, "WRITING").andExpect(status().isOk()).andExpect(jsonPath("$.timeLimitSec").value(120));
        walkTo(t, e, "SPEAKING");
        assertEquals("SPEAKING", stage(t));
        assertFalse(state(t).at("/live/canDefer").asBoolean());
        finishSpeaking(t).andExpect(status().isOk()).andExpect(jsonPath("$.live.stage").value("GRADING"));
        assertEquals("SPEAKING", current(guest(e.bank(), link.token()))); // lượt mới theo thứ tự mới
    }

    @Test
    void speakingCanBeDeferredAndComesBackLast() throws Exception {
        var e = speakingBank();
        var t = guest(e);
        String teacher = withRole("TEACHER").accessToken();
        send(MockMvcRequestBuilders.post(grading(t) + "/speaking/claim"), teacher).andExpect(status().isOk());
        defer(t).andExpect(status().isOk()).andExpect(jsonPath("$.live.stage").value("READY"))
                .andExpect(jsonPath("$.live.steps[2].skill").value("SPEAKING"))
                .andExpect(jsonPath("$.live.speaking").value(nullValue()));
        // giáo viên đang chấm vẫn giữ bài; khách tới lượt Nói lại mới nhả
        String free = "select count(*) from placement_manual_grades where attempt_id = ? and skill = 'SPEAKING' and grader_id is null";
        assertEquals(0, count(free, t.id()));
        speakingPaper(t).andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("placement_speaking_closed"));
        for (var call : List.of(defer(t), finishSpeaking(t))) {
            call.andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("placement_step_closed"));
        }
        walkTo(t, e, "SPEAKING");
        assertEquals(1, count(free, t.id()));
        assertFalse(state(t).at("/live/canDefer").asBoolean());
        defer(t).andExpect(status().isConflict());
        speakingPaper(t).andExpect(status().isOk());
        finishSpeaking(t).andExpect(status().isOk()).andExpect(jsonPath("$.live.stage").value("GRADING"));
    }

    @Test
    void savingTheSpeakingBandFinishesThePart() throws Exception {
        var e = speakingBank();
        var inRoom = guest(e);
        grade(inRoom, "SPEAKING", 6.0);
        var moved = state(inRoom);
        assertEquals("READY", moved.at("/live/stage").asText());
        assertEquals("READING", current(inRoom));
        assertTrue(moved.at("/live/speaking").isNull()); // đã có band thì không trả link phòng
        finishSpeaking(inRoom).andExpect(status().isOk());

        var deferred = guest(e);
        defer(deferred).andExpect(status().isOk());
        grade(deferred, "SPEAKING", 6.0);
        assertEquals("READING", current(deferred));
        walkTo(deferred, e, "");
        assertEquals("GRADING", stage(deferred));
    }

    @Test
    void overdueStepIsSubmittedFromDraftByJobOrOnRead() throws Exception {
        var e = writingBank();
        var viaJob = guest(e);
        var viaRead = guest(e);
        for (var t : List.of(viaJob, viaRead)) {
            start(t, "READING").andExpect(status().isOk());
            draft(t, "READING", right(e.reading())).andExpect(status().isOk());
        }
        clock.set(Instant.now().plusSeconds(3600 + 31));
        draft(viaJob, "READING", right(e.reading())).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("attempt_time_up"));
        start(viaJob, "READING").andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("attempt_time_up"));
        assertEquals("READY", stage(viaRead));
        timeoutJob.tick();
        for (var t : List.of(viaJob, viaRead)) {
            assertEquals("WRITING", current(t));
            assertEquals(7.0, state(t).at("/result/skills/READING/band").asDouble());
        }
        assertEquals(0, count("select count(*) from placement_attempts where id in (?, ?) and submitted_at is not null",
                viaJob.id(), viaRead.id()));
        // đường một đồng hồ không đụng được lượt theo từng phần
        for (var call : List.of(as(viaJob, put(url(viaJob, "/draft")), Map.of("answers", List.of())),
                as(viaJob, MockMvcRequestBuilders.post(url(viaJob, "/submit")), null))) {
            call.andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("placement_step_closed"));
        }
    }

    @Test
    void submitRacingAutoSubmitCountsOnce() throws Exception {
        var e = writingBank();
        var t = guest(e);
        walkTo(t, e, "WRITING");
        start(t, "WRITING").andExpect(status().isOk());
        draft(t, "WRITING", texts(e, "nháp")).andExpect(status().isOk());
        clock.set(Instant.now().plusSeconds(3600 + 31));
        Callable<Integer> submit = () -> code(submit(t, "WRITING", texts(e, "sau giờ")));
        Callable<Integer> job = () -> {
            timeoutJob.tick();
            return 0;
        };
        var codes = parallel(List.of(submit, job, submit));
        assertTrue(codes.stream().filter(c -> c == 200).count() <= 1, codes.toString());
        assertEquals("nháp", jdbc.queryForObject("select answers -> 0 ->> 'text' from placement_steps where attempt_id = ?"
                + " and skill = 'WRITING'", String.class, t.id()));
        assertEquals(1, count("select count(*) from placement_manual_grades where attempt_id = ?", t.id()));
    }

    /** Người soạn gỡ câu trong lúc khách đang thi: bài đã viết vẫn lưu, nộp được; phần chưa bắt đầu mà hết câu thì báo. */
    @Test
    void removedQuestionsDoNotLoseTheEssayOrStartTheClock() throws Exception {
        var e = writingBank();
        var writing = guest(e);
        var waiting = guest(e);
        walkTo(writing, e, "WRITING");
        walkTo(waiting, e, "WRITING");
        start(writing, "WRITING").andExpect(status().isOk());
        asAdmin(MockMvcRequestBuilders.delete(CMS + "/questions/" + e.writing()), null).andExpect(status().is2xxSuccessful());
        start(waiting, "WRITING").andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("placement_writing_unavailable"));
        assertEquals("READY", stage(waiting));
        draft(writing, "WRITING", texts(e, "bản nháp")).andExpect(status().isOk());
        submit(writing, "WRITING", texts(e, "bài hoàn chỉnh")).andExpect(status().isOk());
        asAdmin(get(grading(writing)), null).andExpect(status().isOk())
                .andExpect(jsonPath("$.writing.questions[0].text").value("bài hoàn chỉnh"));
    }

    @Test
    void lastSeatGoesToExactlyOneAndSeatsNeverDropBelowUsed() throws Exception {
        var e = speakingBank();
        var link = session(e.bank(), Map.of("maxUses", 1));
        var calls = new ArrayList<Callable<Integer>>();
        for (int i = 0; i < 6; i++) {
            calls.add(() -> code(post(PL, startBody(e.bank(), link.token()), newIp())));
        }
        var codes = parallel(calls);
        assertEquals(1, codes.stream().filter(c -> c == 201).count(), codes.toString());
        assertEquals(5, codes.stream().filter(c -> c == 404).count(), codes.toString());
        assertEquals(1, count("select used_count from placement_links where id = ?", link.id()));
        assertEquals(1, count("select count(*) from placement_attempts where link_id = ?", link.id()));

        for (int round = 0; round < 4; round++) {
            var pair = session(e.bank(), Map.of("maxUses", 2));
            guest(e.bank(), pair.token());
            parallel(List.of(() -> code(asAdmin(put(ADMIN + "/sessions/" + pair.id()), Map.of("name", "x", "maxUses", 1))),
                    () -> code(post(PL, startBody(e.bank(), pair.token()), newIp()))));
            assertTrue(count("select used_count from placement_links where id = ?", pair.id())
                    <= count("select max_uses from placement_links where id = ?", pair.id()));
        }
    }

    @Test
    void closedOrExpiredSessionTakesNoNewGuestButStartedOnesFinish() throws Exception {
        var e = speakingBank();
        var closed = session(e.bank());
        var expired = session(e.bank());
        var inside = guest(e.bank(), closed.token());
        var late = guest(e.bank(), expired.token());
        // nhập sai hoặc sai đề không trừ số người
        post(PL, Map.of("testId", e.bank(), "fullName", "A", "phone", "1", "linkToken", closed.token()), newIp())
                .andExpect(status().isBadRequest());
        post(PL, startBody(e.bank() + 1000, closed.token()), newIp()).andExpect(status().isNotFound());
        assertEquals(1, count("select used_count from placement_links where id = ?", closed.id()));
        asAdmin(MockMvcRequestBuilders.post(ADMIN + "/sessions/" + closed.id() + "/close"), null).andExpect(status().isOk());
        jdbc.update("update placement_links set expires_at = now() - interval '1 second' where id = ?", expired.id());
        for (var dead : List.of(closed, expired)) {
            post(PL, startBody(e.bank(), dead.token()), newIp()).andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.error.code").value("placement_link_invalid"));
            post("/api/placement/links/resolve", Map.of("token", dead.token()), newIp()).andExpect(status().isNotFound());
        }
        for (var t : List.of(inside, late)) {
            walkTo(t, e, "");
            assertEquals("GRADING", stage(t));
        }
        // link sai không rơi về đường mặc định
        post(PL, startBody(e.bank(), "sai"), newIp()).andExpect(status().isNotFound());
        post(PL, startBody(e.bank(), ""), newIp()).andExpect(status().isNotFound());
    }

    @Test
    void roomLinkFollowsOnlyItsOwnSessionAtTheSpeakingPart() throws Exception {
        var e = speakingBank();
        var roomed = session(e.bank(), Map.of("maxUses", 0, "roomUrl", ROOM, "skillOrder", List.of("READING", "SPEAKING")));
        var plain = session(e.bank());
        var mine = guest(e.bank(), roomed.token());
        var other = guest(e.bank(), plain.token());
        assertHidden(state(mine), ROOM);
        assertHidden(state(other), ROOM);
        assertTrue(state(other).at("/live/speaking/roomUrl").isNull());
        walkTo(mine, e, "SPEAKING");
        assertEquals(ROOM, state(mine).at("/live/speaking/roomUrl").asText());
        asAdmin(MockMvcRequestBuilders.patch(ADMIN + "/sessions/" + roomed.id() + "/room"), Map.of("roomUrl", ROOM + "-2"))
                .andExpect(status().isOk());
        assertEquals(ROOM + "-2", state(mine).at("/live/speaking/roomUrl").asText()); // luôn theo giá trị hiện tại của ca
    }

    @Test
    void defaultPathNeverShowsOrAcceptsWritingOrSpeaking() throws Exception {
        var e = speakingBank();
        var tests = body(mvc.perform(get("/api/placement/tests").header("X-Real-IP", newIp())).andExpect(status().isOk()));
        assertEquals(1, tests.get(0).get("questionCount").asInt());
        var started = body(post(PL, startBody(e.bank(), null), newIp()).andExpect(status().isCreated()));
        assertHidden(started, SECRET_PROMPT, SECRET_PASSAGE, SPEAK_PROMPT, SPEAK_PASSAGE);
        assertEquals(1, started.get("questions").size());
        assertEquals(1800, started.get("timeLimitSec").asInt());
        assertFalse(started.get("live").asBoolean());
        var t = new Taker(started.get("attemptId").asLong(), started.get("guestToken").asText(), null);
        var sneaky = Map.of("answers", List.of(Map.of("questionId", e.writing(), "answer", Map.of("text", "x"))));
        as(t, put(url(t, "/draft")), sneaky).andExpect(status().isBadRequest());
        as(t, MockMvcRequestBuilders.post(url(t, "/submit")), sneaky).andExpect(status().isBadRequest());
        as(t, MockMvcRequestBuilders.post(url(t, "/submit")), right(e.reading())).andExpect(status().isOk());
        var state = state(t);
        assertHidden(state, SECRET_PROMPT, SPEAK_PROMPT);
        assertFalse(state.has("live"));
        assertEquals(7.0, state.at("/result/overallBand").asDouble());
        assertEquals(0, state.at("/result/pendingSkills").size());
        for (var call : List.of(start(t, "WRITING"), finishSpeaking(t), defer(t))) {
            call.andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("placement_step_closed"));
        }
        speakingPaper(t).andExpect(status().isConflict());
    }

    @Test
    void resumeOnAnotherDeviceContinuesAtEveryStage() throws Exception {
        var e = speakingBank();
        var t = guest(e);
        String code = state(t).at("/live/code").asText();
        var typed = code.substring(0, 4).toLowerCase() + " - " + code.substring(4);
        for (String expected : List.of("SPEAKING", "READING", "WRITING", "")) {
            var resumed = body(post("/api/placement/resume", Map.of("phone", "+84 912 345 678", "code", typed), newIp())
                    .andExpect(status().isOk()));
            var fresh = new Taker(resumed.get("attemptId").asLong(), resumed.get("guestToken").asText(), null);
            assertEquals(t.id(), fresh.id());
            assertNotEquals(t.token(), fresh.token());
            as(t, get(url(t, "")), null).andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.error.code").value("placement_token_invalid"));
            assertEquals(expected, current(fresh));
            if (!expected.isEmpty()) {
                complete(fresh, e);
            }
            t = fresh;
        }
    }

    @Test
    void resumeBlocksGuessing() throws Exception {
        var e = writingBank();
        String code = state(guest(e)).at("/live/code").asText();
        String ip = newIp();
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
    void learnerReopensTheSameAttemptAndRetakesAreNotCounted() throws Exception {
        var e = writingBank();
        jdbc.update("update placement_config set max_retakes = 0");
        jdbc.update("update courses set band_from = null, band_to = null");
        var u = register(newEmail(), PASSWORD);
        var account = login(u.email(), PASSWORD);
        var link = session(e.bank());
        send(get("/api/placement/my-live"), account.accessToken()).andExpect(jsonPath("$.attemptId").value(nullValue()));
        mvc.perform(get("/api/placement/my-live")).andExpect(status().isUnauthorized());
        var plain = learner(account, e, null);
        var linked = learner(account, e, link.token());
        assertNotEquals(plain.id(), linked.id()); // lượt dở của hai đường không lẫn nhau
        // lượt theo từng phần không hết giờ chung
        jdbc.update("update placement_attempts set started_at = now() - interval '1 day', deadline_at = now() - interval '1 day'"
                + " where id = ?", linked.id());
        assertEquals(linked.id(), learner(account, e, link.token()).id());
        assertEquals(1, count("select used_count from placement_links where id = ?", link.id()));
        send(get("/api/placement/my-live"), account.accessToken()).andExpect(jsonPath("$.attemptId").value(linked.id()));
        walkTo(linked, e, "");
        send(get("/api/placement/my-live"), account.accessToken()).andExpect(jsonPath("$.attemptId").value(linked.id()));
        send(get("/api/me/placement"), account.accessToken()).andExpect(jsonPath("$.result.attemptId").value(linked.id()))
                .andExpect(jsonPath("$.result.pendingSkills[0]").value("WRITING"));
        send(get("/api/me/recommendation"), account.accessToken()).andExpect(jsonPath("$.reason").value("NO_PLACEMENT"));
        grade(linked, "WRITING", 6.0);
        send(get("/api/placement/my-live"), account.accessToken()).andExpect(jsonPath("$.attemptId").value(nullValue()));
        // vào bằng mã bài của tài khoản: phải đăng nhập
        post("/api/placement/resume", Map.of("phone", "0912345678", "code", state(linked).at("/live/code").asText()), newIp())
                .andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("placement_login_required"));
    }

    private Taker learner(Account a, Exam e, String linkToken) throws Exception {
        var started = body(send(MockMvcRequestBuilders.post(PL).contentType("application/json")
                .content(json.writeValueAsString(startBody(e.bank(), linkToken))), a.accessToken()).andExpect(status().isCreated()));
        return new Taker(started.get("attemptId").asLong(), null, a.accessToken());
    }

    @Test
    void cleanupDeletesOnlyEmptyGuestAttempts() throws Exception {
        var e = speakingBank();
        var link = session(e.bank());
        var empty = guest(e.bank(), link.token());
        var skipped = guest(e.bank(), link.token());
        var spoke = guest(e.bank(), link.token());
        var drafted = guest(e.bank(), link.token());
        var graded = guest(e.bank(), link.token());
        defer(skipped).andExpect(status().isOk());
        start(skipped, "READING").andExpect(status().isOk());
        submit(skipped, "READING", Map.of("answers", List.of())).andExpect(status().isOk());
        finishSpeaking(spoke).andExpect(status().isOk());
        defer(drafted).andExpect(status().isOk());
        start(drafted, "READING").andExpect(status().isOk());
        draft(drafted, "READING", right(e.reading())).andExpect(status().isOk());
        grade(graded, "SPEAKING", 5.0);
        jdbc.update("update placement_steps set finished_at = null where attempt_id = ?", graded.id()); // chỉ còn band giữ lượt
        clock.set(Instant.now().plus(Duration.ofDays(4)));
        cleanupJob.tick();
        for (var t : List.of(empty, skipped)) {
            assertEquals(0, count("select count(*) from placement_attempts where id = ?", t.id()));
        }
        for (var t : List.of(spoke, drafted, graded)) {
            assertEquals(1, count("select count(*) from placement_attempts where id = ?", t.id()));
        }
    }
}
