package com.pps.smartenglish.placement;

import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.support.MutableClockConfig;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** FR-TEST-01/02, FR-ADM-06, D-262 đợt 3: thi Nói và band tổng 4 kỹ năng (đặc tả 16, 16.7). */
@Import(MutableClockConfig.class)
class PlacementSpeakingTest extends PlacementLiveFixtures {

    private static final String SPEAK_PROMPT = "ĐỀ NÓI BÍ MẬT";
    private static final String SPEAK_PASSAGE = "THẺ GỢI Ý BÍ MẬT";
    private static final String ROOM = "https://meet.google.com/abc-ca-chung";

    private long speakingBankId;

    private Writing speakingBank() throws Exception {
        var bank = writingBank();
        long group = body(asAdmin(MockMvcRequestBuilders.post(CMS + "/banks/" + bank.bank() + "/groups"),
                Map.of("title", "Speaking", "passageHtml", "<p>" + SPEAK_PASSAGE + "</p>")).andExpect(status().isCreated()))
                .get("id").asLong();
        asAdmin(MockMvcRequestBuilders.post(CMS + "/banks/" + bank.bank() + "/questions"), Map.of("type", "SPEAKING",
                "prompt", SPEAK_PROMPT, "groupId", group, "payload", Map.of("part", 2, "prompt", SPEAK_PROMPT, "cueCard", List.of("a"))))
                .andExpect(status().isCreated());
        speakingBankId = bank.bank();
        return bank;
    }

    private long roomSession(Instant startsAt, String room) throws Exception {
        return body(asAdmin(MockMvcRequestBuilders.post(ADMIN + "/sessions"), Map.of("startsAt", startsAt.toString(),
                "entryUntil", startsAt.plusSeconds(600).toString(), "capacity", 10, "roomUrl", room))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.roomUrl").value(room))).get("id").asLong();
    }

    private static void assertNoSpeaking(JsonNode response) {
        String raw = response.toString();
        assertFalse(raw.contains(SPEAK_PROMPT), raw);
        assertFalse(raw.contains(SPEAK_PASSAGE), raw);
    }

    /** Lượt đã nộp Viết ở ca có link phòng chung; đồng hồ để ở giờ thật. */
    private Taker written(Writing bank) throws Exception {
        var t = guest(bank.bank(), link(bank.bank(), null).token());
        submitAuto(t, bank);
        choose(t, roomSession(Instant.now().plusSeconds(300), ROOM)).andExpect(status().isOk());
        clock.set(Instant.now().plusSeconds(301));
        assertNoSpeaking(body(startWriting(t).andExpect(status().isOk())));
        as(t, get(url(t, "/speaking")), null).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("placement_speaking_closed"));
        assertNoSpeaking(state(t));
        as(t, MockMvcRequestBuilders.post(url(t, "/writing/submit")), texts(bank, "bài viết")).andExpect(status().isOk());
        clock.reset();
        return t;
    }

    private String grading(Taker t, String tail) {
        return ADMIN + "/grading/" + t.id() + tail;
    }

    private ResultActions staff(Account who, String url, Object body) throws Exception {
        var req = url.endsWith("/speaking") || url.endsWith("/writing") ? put(url) : MockMvcRequestBuilders.post(url);
        if (body != null) {
            req.contentType("application/json").content(json.writeValueAsString(body));
        }
        return send(req, who.accessToken());
    }

    private String adminStatus(Taker t) throws Exception {
        return body(asAdmin(get(ADMIN + "/results/" + t.id()), null)).get("status").asText();
    }

    /** Chỉ nhật ký của đầu vào: DB test dùng chung, nhật ký buổi học của lớp có link phòng riêng. */
    private long roomsInAudit() {
        return count("select count(*) from audit_logs where target_type like 'PLACEMENT%'"
                + " and concat(before_value::text, after_value::text) ~ 'zoom.us|meet.google|ca-chung'");
    }

    private int queued(Taker t, String query) throws Exception {
        var data = body(asAdmin(get(ADMIN + "/grading?limit=100&" + query), null)).get("data");
        int n = 0;
        for (var row : data) {
            n += row.get("attemptId").asLong() == t.id() ? 1 : 0;
        }
        return n;
    }

    @Test
    void fourSkillsFromLinkToOverallBandWithoutLeaks() throws Exception {
        var bank = speakingBank();
        var link = link(bank.bank(), null);
        var resolved = body(post("/api/placement/links/resolve", Map.of("token", link.token()), newIp()).andExpect(status().isOk()));
        assertEquals(1, resolved.at("/questionsBySkill/SPEAKING").asInt());
        assertEquals(1, resolved.get("questionCount").asInt());
        assertNoSpeaking(resolved);
        assertNoSpeaking(body(mvc.perform(get("/api/placement/tests").header("X-Real-IP", newIp()))));
        var plain = body(post(PL, startBody(bank.bank(), null), newIp()).andExpect(status().isCreated()));
        assertNoSpeaking(plain);
        as(new Taker(plain.get("attemptId").asLong(), plain.get("guestToken").asText(), null),
                get(PL + "/" + plain.get("attemptId").asLong() + "/speaking"), null).andExpect(status().isConflict());

        var t = written(bank);
        var state = state(t);
        assertEquals("SPEAKING", state.at("/live/stage").asText());
        assertFalse(state.at("/live/speaking/invited").asBoolean());
        assertTrue(state.at("/live/speaking/roomUrl").isNull());
        assertFalse(state.toString().contains(ROOM));
        assertEquals(List.of("WRITING", "SPEAKING"), List.of(state.at("/result/pendingSkills/0").asText(),
                state.at("/result/pendingSkills/1").asText()));
        assertEquals("SPEAKING", adminStatus(t));
        var paper = body(as(t, get(url(t, "/speaking")), null).andExpect(status().isOk()));
        assertEquals(1, paper.get("questions").size());
        assertEquals(1, paper.get("groups").size());
        assertTrue(paper.toString().contains(SPEAK_PASSAGE));
        assertFalse(paper.toString().contains(SECRET_PASSAGE));
        as(new Taker(t.id(), "sai", null), get(url(t, "/speaking")), null).andExpect(status().isForbidden());
        assertEquals(1, queued(t, "skill=SPEAKING"));
        assertEquals(2, queued(t, "status=WAITING"));

        var teacher = withRole("TEACHER");
        staff(teacher, grading(t, "/speaking/invite"), Map.of("roomUrl", ROOM)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("placement_grade_not_holder"));
        staff(teacher, grading(t, "/speaking/claim"), null).andExpect(status().isOk())
                .andExpect(jsonPath("$.speaking.mine").value(true)).andExpect(jsonPath("$.speaking.available").value(true))
                .andExpect(jsonPath("$.speaking.sessionRoomUrl").value(ROOM)).andExpect(jsonPath("$.speaking.questions.length()").value(1))
                .andExpect(jsonPath("$.mine").value(false));
        staff(teacher, grading(t, "/speaking/invite"), Map.of("roomUrl", "")).andExpect(status().isOk());
        var invited = state(t);
        assertTrue(invited.at("/live/speaking/invited").asBoolean());
        assertTrue(invited.at("/live/speaking/roomUrl").isNull());
        String own = "https://zoom.us/j/rieng";
        staff(teacher, grading(t, "/speaking/invite"), Map.of("roomUrl", own)).andExpect(status().isOk());
        assertEquals(own, state(t).at("/live/speaking/roomUrl").asText());

        // Nói trước, Viết sau: band tổng chỉ có khi đủ
        staff(teacher, grading(t, "/speaking"), Map.of("band", 6.0, "comment", "Nói ổn")).andExpect(status().isOk());
        var half = state(t);
        assertEquals("GRADING", half.at("/live/stage").asText());
        assertTrue(half.at("/result/overallBand").isNull());
        assertEquals(6.0, half.at("/result/manualSkills/SPEAKING/band").asDouble());
        assertEquals("GRADING", adminStatus(t));
        staff(teacher, grading(t, "/speaking/invite"), Map.of("roomUrl", own)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("placement_speaking_closed"));
        staff(teacher, grading(t, "/speaking/absent"), null).andExpect(status().isConflict());
        staff(teacher, grading(t, "/claim"), null).andExpect(status().isOk());
        staff(teacher, grading(t, "/writing"), Map.of("band", 7.0)).andExpect(status().isOk())
                .andExpect(jsonPath("$.band").value(7.0)).andExpect(jsonPath("$.speaking.band").value(6.0));
        var done = state(t);
        assertEquals("DONE", done.at("/live/stage").asText());
        assertEquals(6.5, done.at("/result/overallBand").asDouble()); // (7 + 7 + 6) / 3
        assertEquals("DONE", adminStatus(t));
        staff(teacher, grading(t, "/speaking"), Map.of("band", 8.0)).andExpect(status().isOk());
        assertEquals(7.5, state(t).at("/result/overallBand").asDouble());
        assertEquals(0, roomsInAudit());
    }

    @Test
    void absentThenRetakeKeepsWritingBand() throws Exception {
        var bank = speakingBank();
        var t = written(bank);
        var teacher = withRole("TEACHER");
        long first = jdbc.queryForObject("select session_id from placement_attempts where id = ?", Long.class, t.id());
        // chấm khi chưa mời, chưa chấm Viết cũng được; ở đây chấm Viết trước rồi mới vắng
        staff(teacher, grading(t, "/claim"), null).andExpect(status().isOk());
        staff(teacher, grading(t, "/writing"), Map.of("band", 7.0)).andExpect(status().isOk());
        staff(teacher, grading(t, "/speaking/claim"), null).andExpect(status().isOk());
        staff(teacher, grading(t, "/speaking/absent"), null).andExpect(status().isOk())
                .andExpect(jsonPath("$.speaking.holder").value(nullValue())).andExpect(jsonPath("$.speaking.available").value(false));
        var absent = state(t);
        assertEquals("CHOOSE_SESSION", absent.at("/live/stage").asText());
        assertEquals("ABSENT", absent.at("/live/sessionIssue").asText());
        assertEquals("ABSENT", adminStatus(t));
        assertEquals(1, queued(t, "status=ABSENT"));
        assertEquals(0, queued(t, "skill=SPEAKING"));
        asAdmin(get(ADMIN + "/results?status=ABSENT&limit=100"), null)
                .andExpect(jsonPath("$.data[?(@.id==" + t.id() + ")]").isNotEmpty());
        // bấm nhầm hoặc khách tới muộn: nhận lại là gỡ dấu vắng
        staff(teacher, grading(t, "/speaking/claim"), null).andExpect(status().isOk())
                .andExpect(jsonPath("$.speaking.mine").value(true)).andExpect(jsonPath("$.speaking.absentAt").value(nullValue()));
        assertEquals("SPEAKING", stage(t));
        assertEquals(false, state(t).at("/live/speaking/invited").asBoolean());
        staff(teacher, grading(t, "/speaking/absent"), null).andExpect(status().isOk());
        choose(t, first).andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("placement_session_unavailable"));
        as(t, get(url(t, "/sessions")), null).andExpect(jsonPath("$[?(@.id==" + first + ")]").isEmpty());

        long second = roomSession(Instant.now().plusSeconds(1000), ROOM);
        asAdmin(MockMvcRequestBuilders.patch(ADMIN + "/sessions/" + second + "/room"), Map.of()).andExpect(status().isBadRequest());
        choose(t, second).andExpect(status().isOk()).andExpect(jsonPath("$.live.stage").value("WAITING"))
                .andExpect(jsonPath("$.live.retake").value(true)).andExpect(jsonPath("$.live.speaking.invited").value(false))
                .andExpect(jsonPath("$.result.manualSkills.WRITING.band").value(7.0));
        assertEquals("BOOKED", adminStatus(t));
        assertEquals(1, queued(t, "skill=WRITING&sessionId=" + first)); // bài Viết ở lại ca đã thi
        assertEquals(0, queued(t, "sessionId=" + second));
        assertEquals(0, queued(t, "skill=SPEAKING"));
        staff(teacher, grading(t, "/speaking/claim"), null).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("placement_speaking_closed"));
        startWriting(t).andExpect(status().isConflict());

        asAdmin(MockMvcRequestBuilders.delete(ADMIN + "/sessions/" + second + "/attempts/" + t.id()), null)
                .andExpect(status().isNoContent());
        assertEquals("CHOOSE_SESSION", stage(t));
        assertEquals("NEED_SESSION", adminStatus(t));
        long third = roomSession(Instant.now().plusSeconds(1000), ROOM);
        choose(t, third).andExpect(status().isOk());
        asAdmin(MockMvcRequestBuilders.post(ADMIN + "/sessions/" + third + "/cancel"), null).andExpect(status().isOk());
        assertEquals("CANCELLED", state(t).at("/live/sessionIssue").asText());
        assertEquals("NEED_SESSION", adminStatus(t));

        long fourth = roomSession(Instant.now().plusSeconds(300), ROOM);
        choose(t, fourth).andExpect(status().isOk());
        clock.set(Instant.now().plusSeconds(301));
        assertEquals("SPEAKING", stage(t));
        assertEquals("SPEAKING", adminStatus(t));
        assertEquals(1, queued(t, "skill=SPEAKING"));
        choose(t, first).andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("placement_session_locked"));
        staff(teacher, grading(t, "/speaking/claim"), null).andExpect(status().isOk());
        staff(teacher, grading(t, "/speaking/invite"), Map.of()).andExpect(status().isOk());
        asAdmin(MockMvcRequestBuilders.delete(ADMIN + "/sessions/" + fourth + "/attempts/" + t.id()), null)
                .andExpect(status().isConflict());
        asAdmin(MockMvcRequestBuilders.post(ADMIN + "/sessions/" + fourth + "/cancel"), null).andExpect(status().isOk());
        assertEquals("SPEAKING", stage(t)); // đã mời thì hủy ca không đổi gì
        assertEquals("SPEAKING", adminStatus(t));
        staff(teacher, grading(t, "/speaking"), Map.of("band", 7.0)).andExpect(status().isOk());
        assertEquals(7.0, state(t).at("/result/overallBand").asDouble());
    }

    @Test
    void cancelledSessionDoesNotAffectTheFirstSpeakingExam() throws Exception {
        var bank = speakingBank();
        var t = written(bank);
        long session = jdbc.queryForObject("select session_id from placement_attempts where id = ?", Long.class, t.id());
        asAdmin(MockMvcRequestBuilders.post(ADMIN + "/sessions/" + session + "/cancel"), null).andExpect(status().isOk());
        assertEquals("SPEAKING", stage(t));
        assertEquals("SPEAKING", adminStatus(t));
        var teacher = withRole("TEACHER");
        staff(teacher, grading(t, "/speaking/claim"), null).andExpect(status().isOk());
        staff(teacher, grading(t, "/speaking"), Map.of("band", 5.0)).andExpect(status().isOk());
    }

    @Test
    void speakingClaimAndActionsAreSerialized() throws Exception {
        var bank = speakingBank();
        var first = withRole("TEACHER");
        var second = withRole("TEACHER");
        for (int round = 0; round < 3; round++) {
            var t = written(bank);
            var codes = parallel(List.of(() -> code(staff(first, grading(t, "/speaking/claim"), null)),
                    () -> code(staff(second, grading(t, "/speaking/claim"), null))));
            assertEquals(List.of(200, 409), codes.stream().sorted().toList());
            var holder = codes.get(0) == 200 ? first : second;
            var all = parallel(List.of(() -> code(staff(holder, grading(t, "/speaking/invite"), Map.of())),
                    () -> code(staff(holder, grading(t, "/speaking/absent"), null)),
                    () -> code(staff(holder, grading(t, "/speaking"), Map.of("band", 6.0)))));
            assertTrue(all.stream().allMatch(c -> c == 200 || c == 409), all.toString());
            assertEquals(1, count("select count(*) from placement_attempts a join placement_manual_grades g on g.attempt_id = a.id"
                    + " and g.skill = 'SPEAKING' where a.id = ? and (g.band is null) <> (a.speaking_absent_at is null)", t.id()),
                    all.toString()); // có band hoặc bị vắng, không cả hai
        }
    }

    @Test
    void roomLinksMustBeHttpsAndAreGuardedByPermission() throws Exception {
        var bank = speakingBank();
        var t = written(bank);
        var teacher = withRole("TEACHER");
        var support = withRole("SUPPORT");
        var student = register(newEmail(), PASSWORD);
        long session = roomSession(Instant.now().plusSeconds(300), ROOM);
        String room = ADMIN + "/sessions/" + session + "/room";
        staff(teacher, grading(t, "/speaking/claim"), null).andExpect(status().isOk());
        for (String bad : new String[] {"http://meet.google.com/a", "javascript:alert(1)", "https://user@meet.google.com/a",
                "https://localhost/a", "https:/a", "https://meet.google.com/" + "a".repeat(500)}) {
            send(patch(room).contentType("application/json").content(json.writeValueAsString(Map.of("roomUrl", bad))),
                    teacher.accessToken()).andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.details.roomUrl").exists());
            staff(teacher, grading(t, "/speaking/invite"), Map.of("roomUrl", bad)).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.error.details.roomUrl").exists());
            asAdmin(MockMvcRequestBuilders.post(ADMIN + "/sessions"), Map.of("startsAt", Instant.now().plusSeconds(300).toString(),
                    "entryUntil", Instant.now().plusSeconds(900).toString(), "roomUrl", bad)).andExpect(status().isBadRequest());
        }
        var other = "https://zoom.us/j/1";
        send(patch(room).contentType("application/json").content(json.writeValueAsString(Map.of("roomUrl", other))),
                teacher.accessToken()).andExpect(status().isOk()).andExpect(jsonPath("$.roomUrl").value(other));
        mvc.perform(patch(room).contentType("application/json").content("{}")).andExpect(status().isUnauthorized());
        for (var denied : new String[] {support.accessToken(), student.accessToken()}) {
            send(patch(room).contentType("application/json").content("{}"), denied).andExpect(status().isForbidden());
        }
        // PUT không gửi roomUrl thì giữ; gửi rỗng hoặc null thì xóa
        var times = new HashMap<String, Object>(Map.of("startsAt", Instant.now().plusSeconds(300).toString(),
                "entryUntil", Instant.now().plusSeconds(900).toString()));
        asAdmin(put(ADMIN + "/sessions/" + session), times).andExpect(jsonPath("$.roomUrl").value(other));
        times.put("roomUrl", null);
        asAdmin(put(ADMIN + "/sessions/" + session), times).andExpect(jsonPath("$.roomUrl").value(nullValue()));
        assertEquals(0, roomsInAudit());

        for (String tail : new String[] {"/speaking/claim", "/speaking/release", "/speaking/invite", "/speaking/absent", "/speaking"}) {
            staff(support, grading(t, tail), Map.of("band", 6.0)).andExpect(status().isForbidden());
            mvc.perform(tail.equals("/speaking") ? put(grading(t, tail)) : MockMvcRequestBuilders.post(grading(t, tail)))
                    .andExpect(status().isUnauthorized());
        }
        var second = withRole("TEACHER");
        staff(second, grading(t, "/speaking/release"), null).andExpect(status().isForbidden());
        asAdmin(MockMvcRequestBuilders.post(grading(t, "/speaking/release")), null).andExpect(status().isOk());
        asAdmin(get(ADMIN + "/grading?skill=x"), null).andExpect(status().isBadRequest());
    }

    @Test
    void cmsRulesForSpeakingQuestions() throws Exception {
        var bank = speakingBank();
        String questions = CMS + "/banks/" + bank.bank() + "/questions";
        var payload = Map.of("part", 1, "prompt", "p");
        assertEquals(1, count("select count(*) from questions where bank_id = ? and skill = 'SPEAKING'", speakingBankId));
        for (var bad : List.of(Map.of("type", "SPEAKING", "prompt", "p", "payload", payload, "skill", "READING"),
                Map.of("type", "SPEAKING", "prompt", "p", "payload", Map.of("prompt", "p"), "variant", "AFTER_AUDIO"))) {
            asAdmin(MockMvcRequestBuilders.post(questions), bad).andExpect(status().isBadRequest());
        }
        long cefr = body(asAdmin(MockMvcRequestBuilders.post(CMS + "/placement/banks"),
                Map.of("title", "CEFR", "timeLimitSec", 600, "kind", "CEFR"))).get("id").asLong();
        asAdmin(MockMvcRequestBuilders.post(CMS + "/banks/" + cefr + "/questions"),
                Map.of("type", "SPEAKING", "prompt", "p", "payload", payload)).andExpect(status().isBadRequest());

        long noWriting = publishedBank();
        asAdmin(MockMvcRequestBuilders.post(CMS + "/banks/" + noWriting + "/questions"),
                Map.of("type", "SPEAKING", "prompt", "p", "payload", payload)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.skill").value("SPEAKING"));
        asAdmin(MockMvcRequestBuilders.post(CMS + "/placement/banks/" + noWriting + "/publish"), null).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.detailCodes.questions").value("placement_speaking_needs_writing"));
    }
}
