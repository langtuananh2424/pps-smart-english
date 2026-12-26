package com.pps.smartenglish.placement;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.support.MutableClockConfig;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** FR-ADM-06, D-263: ca thi, hàng chờ chấm, kết quả và soạn đề phía nhân viên. */
@Import(MutableClockConfig.class)
class AdminPlacementLiveTest extends PlacementLiveFixtures {

    private static final String SESSIONS = ADMIN + "/sessions";
    private static final String RESULTS = ADMIN + "/results";

    private ResultActions call(Account a, HttpMethod method, String url, Object body) throws Exception {
        var req = MockMvcRequestBuilders.request(method, url);
        if (body != null) {
            req.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
        }
        return send(req, a.accessToken());
    }

    @Test
    void eachStaffApiChecksItsPermission() throws Exception {
        var e = speakingBank();
        var link = session(e.bank());
        var t = guest(e.bank(), link.token());
        var teacher = withRole("TEACHER");
        var support = withRole("SUPPORT");
        var user = register(newEmail(), PASSWORD);
        var student = login(user.email(), PASSWORD);
        var reads = List.of(SESSIONS, SESSIONS + "/" + link.id(), SESSIONS + "/" + link.id() + "/attempts", ADMIN + "/grading",
                ADMIN + "/grading/" + t.id(), RESULTS + "/sessions");
        for (String url : reads) {
            mvc.perform(get(url)).andExpect(status().isUnauthorized());
            send(get(url), student.accessToken()).andExpect(status().isForbidden());
            send(get(url), admin.accessToken()).andExpect(status().isOk());
            send(get(url), teacher.accessToken()).andExpect(status().isOk());
        }
        send(get(SESSIONS), support.accessToken()).andExpect(status().isOk());
        send(get(ADMIN + "/grading"), support.accessToken()).andExpect(status().isForbidden());
        for (var who : List.of(teacher, support, student)) {
            call(who, HttpMethod.POST, SESSIONS, sessionBody(e.bank())).andExpect(status().isForbidden());
            call(who, HttpMethod.PUT, SESSIONS + "/" + link.id(), Map.of("name", "x")).andExpect(status().isForbidden());
            call(who, HttpMethod.POST, SESSIONS + "/" + link.id() + "/close", null).andExpect(status().isForbidden());
        }
        var room = Map.of("roomUrl", ROOM);
        call(teacher, HttpMethod.PATCH, SESSIONS + "/" + link.id() + "/room", room).andExpect(status().isOk())
                .andExpect(jsonPath("$.url").value(nullValue())).andExpect(jsonPath("$.roomUrl").value(ROOM));
        call(support, HttpMethod.PATCH, SESSIONS + "/" + link.id() + "/room", room).andExpect(status().isForbidden());
        // link làm bài chỉ cho người có cms.manage
        for (var who : List.of(teacher, support)) {
            send(get(SESSIONS), who.accessToken()).andExpect(content().string(not(containsString(link.token()))));
        }
        send(get(SESSIONS + "/" + link.id()), admin.accessToken()).andExpect(jsonPath("$.url").value(containsString(link.token())));
        mvc.perform(get(ADMIN + "/links")).andExpect(status().isUnauthorized());
    }

    @Test
    void sessionRulesDefaultsAndAuditWithoutSecrets() throws Exception {
        var e = speakingBank();
        var created = body(asAdmin(MockMvcRequestBuilders.post(SESSIONS),
                Map.of("name", " Lớp 9A ", "testId", e.bank(), "roomUrl", ROOM)).andExpect(status().isCreated()));
        long id = created.get("id").asLong();
        String token = created.get("url").asText().split("\\?link=")[1];
        assertEquals("Lớp 9A", created.get("name").asText());
        assertEquals(10, created.get("maxUses").asInt());
        assertEquals("[\"SPEAKING\",\"LISTENING\",\"READING\",\"WRITING\"]", created.get("skillOrder").toString());
        assertTrue(created.get("closedAt").isNull());
        assertEquals(1, count("select count(*) from placement_links where id = ? and expires_at > now() + interval '29 days'"
                + " and expires_at < now() + interval '31 days'", id));
        asAdmin(MockMvcRequestBuilders.post(SESSIONS), Map.of("name", "x", "testId", e.bank(),
                "skillOrder", List.of("SPEAKING", "LISTENING", "READING", "WRITING", "GRAMMAR"))).andExpect(status().isCreated());

        long cefr = body(asAdmin(MockMvcRequestBuilders.post(CMS + "/placement/banks"),
                Map.of("title", "CEFR", "timeLimitSec", 600, "kind", "CEFR"))).get("id").asLong();
        jdbc.update("update question_banks set status = 'PUBLISHED' where id = ?", cefr);
        var bad = new ArrayList<Map.Entry<String, Map<String, Object>>>();
        bad.add(Map.entry("name", Map.of("testId", e.bank())));
        bad.add(Map.entry("name", Map.of("name", " ", "testId", e.bank())));
        bad.add(Map.entry("name", Map.of("name", "a".repeat(201), "testId", e.bank())));
        bad.add(Map.entry("testId", Map.of("name", "x")));
        bad.add(Map.entry("testId", Map.of("name", "x", "testId", 999999999L)));
        bad.add(Map.entry("testId", Map.of("name", "x", "testId", cefr)));
        bad.add(Map.entry("maxUses", Map.of("name", "x", "testId", e.bank(), "maxUses", 1001)));
        bad.add(Map.entry("maxUses", Map.of("name", "x", "testId", e.bank(), "maxUses", -1)));
        bad.add(Map.entry("expiresAt", Map.of("name", "x", "testId", e.bank(), "expiresAt", "2000-01-01T00:00:00Z")));
        bad.add(Map.entry("skillOrder", Map.of("name", "x", "testId", e.bank(), "skillOrder", List.of("READING", "READING"))));
        bad.add(Map.entry("skillOrder", Map.of("name", "x", "testId", e.bank(), "skillOrder", List.of("MATH"))));
        bad.add(Map.entry("roomUrl", Map.of("name", "x", "testId", e.bank(), "roomUrl", "http://a.vn")));
        bad.add(Map.entry("roomUrl", Map.of("name", "x", "testId", e.bank(), "roomUrl", "javascript:alert(1)")));
        for (var b : bad) {
            asAdmin(MockMvcRequestBuilders.post(SESSIONS), b.getValue()).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.error.details." + b.getKey()).exists());
        }

        guest(e.bank(), token);
        guest(e.bank(), token);
        asAdmin(put(SESSIONS + "/" + id), Map.of("name", "x", "maxUses", 1)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("placement_session_capacity"))
                .andExpect(jsonPath("$.error.details.maxUses").exists());
        asAdmin(put(SESSIONS + "/" + id), Map.of("name", "x", "testId", cefr)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.details.testId").exists());
        // hạn đã qua gửi lại y nguyên vẫn sửa được ô khác; vắng ô thì giữ
        jdbc.update("update placement_links set expires_at = '2020-01-01T00:00:00Z' where id = ?", id);
        asAdmin(put(SESSIONS + "/" + id), Map.of("name", "Lớp 9B", "testId", e.bank(), "expiresAt", "2020-01-01T00:00:00Z", "maxUses", 2))
                .andExpect(status().isOk()).andExpect(jsonPath("$.roomUrl").value(ROOM)).andExpect(jsonPath("$.usedCount").value(2))
                .andExpect(jsonPath("$.url").value(containsString(token)));
        var cleared = new java.util.HashMap<String, Object>(Map.of("name", "Lớp 9B"));
        cleared.put("roomUrl", null);
        asAdmin(put(SESSIONS + "/" + id), cleared).andExpect(jsonPath("$.roomUrl").value(nullValue()));
        asAdmin(patch(SESSIONS + "/" + id + "/room"), Map.of("roomUrl", ROOM)).andExpect(status().isOk());

        asAdmin(get(SESSIONS + "?q=lớp 9b"), null).andExpect(jsonPath("$.data[0].id").value(id))
                .andExpect(jsonPath("$.data[0].testTitle").value("Đề đầu vào"));
        asAdmin(get(SESSIONS + "/" + id + "/attempts?limit=1"), null).andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.data[0].phoneMasked").value("091***5678"))
                .andExpect(jsonPath("$.data[0].status").value("IN_PROGRESS"));
        var closed = body(asAdmin(MockMvcRequestBuilders.post(SESSIONS + "/" + id + "/close"), null).andExpect(status().isOk()));
        asAdmin(MockMvcRequestBuilders.post(SESSIONS + "/" + id + "/close"), null).andExpect(status().isOk())
                .andExpect(jsonPath("$.closedAt").value(closed.get("closedAt").asText()));
        asAdmin(get(SESSIONS + "/999999999"), null).andExpect(status().isNotFound());

        assertTrue(count("select count(*) from audit_logs where target_type = 'PLACEMENT_SESSION' and target_id = ?", String.valueOf(id)) >= 4);
        assertEquals(0, count("select count(*) from audit_logs where concat(before_value::text, after_value::text) like ?"
                + " or concat(before_value::text, after_value::text) like ? or concat(before_value::text, after_value::text) like ?",
                "%" + token + "%", "%" + ROOM + "%", "%0912345678%"));
    }

    private JsonNode queue(String query) throws Exception {
        return body(asAdmin(get(ADMIN + "/grading?limit=100" + query), null).andExpect(status().isOk())).get("data");
    }

    private static List<String> rows(JsonNode data) {
        var out = new ArrayList<String>();
        data.forEach(r -> out.add(r.get("attemptId").asLong() + ":" + r.get("skill").asText()));
        return out;
    }

    @Test
    void queuePutsWaitingSpeakersFirstAndHidesDeferredOnes() throws Exception {
        var e = speakingBank();
        var link = session(e.bank(), Map.of("maxUses", 0, "roomUrl", ROOM));
        var written = guest(e.bank(), link.token());
        defer(written).andExpect(status().isOk());
        walkTo(written, e, "SPEAKING");
        finishSpeaking(written).andExpect(status().isOk());
        var first = guest(e.bank(), link.token());
        clock.set(Instant.now().plusSeconds(5));
        var second = guest(e.bank(), link.token());
        var deferred = guest(e.bank(), link.token());
        defer(deferred).andExpect(status().isOk());
        String filter = "&sessionId=" + link.id();
        assertEquals(List.of(first.id() + ":SPEAKING", second.id() + ":SPEAKING", written.id() + ":WRITING", written.id() + ":SPEAKING"),
                rows(queue(filter)));
        var head = queue(filter).get(0);
        assertTrue(head.get("inRoom").asBoolean());
        assertTrue(head.get("submittedAt").isNull());
        assertEquals("Ca thử", head.get("sessionName").asText());
        assertEquals("091***5678", head.get("phoneMasked").asText());
        assertFalse(queue(filter).toString().contains("0912345678"));
        asAdmin(get(grading(first)), null).andExpect(status().isOk()).andExpect(jsonPath("$.writing").value(nullValue()))
                .andExpect(jsonPath("$.sessionId").value(link.id())).andExpect(jsonPath("$.sessionName").value("Ca thử"))
                .andExpect(jsonPath("$.submittedAt").value(nullValue()))
                .andExpect(jsonPath("$.speaking.inRoom").value(true)).andExpect(jsonPath("$.speaking.roomUrl").value(ROOM))
                .andExpect(jsonPath("$.speaking.canGrade").value(false))
                .andExpect(jsonPath("$.speaking.groups[0].passageHtml").value(containsString(SPEAK_PASSAGE)));
        grade(first, "SPEAKING", 6.0);
        assertEquals(List.of(second.id() + ":SPEAKING", written.id() + ":WRITING", written.id() + ":SPEAKING", first.id() + ":SPEAKING"),
                rows(queue(filter)));
        assertEquals(List.of(first.id() + ":SPEAKING"), rows(queue(filter + "&status=GRADED")));
        assertEquals(List.of(written.id() + ":WRITING"), rows(queue(filter + "&skill=WRITING&status=WAITING")));
        for (String bad : new String[] {"status=ABSENT", "skill=READING", "sessionId=x"}) {
            asAdmin(get(ADMIN + "/grading?" + bad), null).andExpect(status().isBadRequest());
        }
    }

    @Test
    void onlyTheHolderGradesAndTwoTeachersCannotBothClaim() throws Exception {
        var e = writingBank();
        var t = guest(e);
        asAdmin(get(grading(t)), null).andExpect(status().isNotFound()); // chưa phần nào vào hàng chấm
        asAdmin(MockMvcRequestBuilders.post(grading(t) + "/claim"), null).andExpect(status().isNotFound());
        walkTo(t, e, "");
        var first = withRole("TEACHER");
        var second = withRole("TEACHER");
        String url = grading(t);
        var codes = parallel(List.of(() -> code(send(MockMvcRequestBuilders.post(url + "/claim"), first.accessToken())),
                () -> code(send(MockMvcRequestBuilders.post(url + "/claim"), second.accessToken()))));
        assertEquals(List.of(200, 409), codes.stream().sorted().toList());
        var holder = codes.get(0) == 200 ? first : second;
        var other = holder == first ? second : first;
        call(other, HttpMethod.PUT, url + "/writing", Map.of("band", 6)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("placement_grade_not_holder"));
        call(holder, HttpMethod.PUT, url + "/writing", Map.of("band", 6.3)).andExpect(status().isBadRequest());
        call(holder, HttpMethod.PUT, url + "/writing", Map.of("band", 9.5)).andExpect(status().isBadRequest());
        send(get(url), holder.accessToken()).andExpect(jsonPath("$.canGrade").value(true)).andExpect(jsonPath("$.phone").value("0912345678"))
                .andExpect(jsonPath("$.writing.questions[0].text").value("Một bài viết ngắn"))
                .andExpect(jsonPath("$.writing.questions[0].wordCount").value(4)).andExpect(jsonPath("$.speaking").value(nullValue()))
                .andExpect(jsonPath("$.skills.READING.band").value(7.0)).andExpect(jsonPath("$.submittedAt").isNotEmpty());
        send(MockMvcRequestBuilders.post(url + "/release"), other.accessToken()).andExpect(status().isForbidden());
        asAdmin(MockMvcRequestBuilders.post(url + "/release"), null).andExpect(status().isOk());
        send(MockMvcRequestBuilders.post(url + "/claim"), other.accessToken()).andExpect(status().isOk());
        call(other, HttpMethod.PUT, url + "/writing", Map.of("band", 6.0, "comment", "Khá")).andExpect(status().isOk());
        assertEquals(6.5, state(t).at("/result/overallBand").asDouble());
        assertEquals("Khá", state(t).at("/result/manualSkills/WRITING/comment").asText());
        // sửa điểm tính lại band tổng và giữ giá trị cũ trong nhật ký
        call(other, HttpMethod.PUT, url + "/writing", Map.of("band", 5.0)).andExpect(status().isOk());
        assertEquals(6.0, state(t).at("/result/overallBand").asDouble());
        var log = jdbc.queryForMap("select before_value::text b, after_value::text a from audit_logs where action = 'PLACEMENT_GRADE'"
                + " and target_id = ? order by id desc limit 1", String.valueOf(t.id()));
        assertTrue(log.get("b").toString().contains("Khá") && log.get("a").toString().contains("\"band\": 5"), log.toString());
    }

    @Test
    void gradingBothSkillsAtOnceStillGivesTheOverallBand() throws Exception {
        var e = speakingBank();
        for (int round = 0; round < 4; round++) {
            var t = guest(e);
            walkTo(t, e, "");
            asAdmin(MockMvcRequestBuilders.post(grading(t) + "/claim"), null).andExpect(status().isOk());
            asAdmin(MockMvcRequestBuilders.post(grading(t) + "/speaking/claim"), null).andExpect(status().isOk());
            var codes = parallel(List.of(() -> code(asAdmin(put(grading(t) + "/writing"), Map.of("band", 6))),
                    () -> code(asAdmin(put(grading(t) + "/speaking"), Map.of("band", 5)))));
            assertEquals(List.of(200, 200), codes);
            assertEquals(6.0, state(t).at("/result/overallBand").asDouble()); // (7 + 6 + 5) / 3
        }
    }

    @Test
    void resultsShowStatusSessionStepsAndCode() throws Exception {
        jdbc.update("delete from placement_attempts");
        var e = speakingBank();
        var link = session(e.bank());
        session(e.bank()); // chưa ai dùng: không có trong bộ lọc
        var t = guest(e.bank(), link.token());
        var plain = guest(e.bank(), null);
        asAdmin(get(RESULTS + "?sessionId=" + link.id()), null).andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].session.id").value(link.id())).andExpect(jsonPath("$.data[0].session.name").value("Ca thử"))
                .andExpect(jsonPath("$.data[0].status").value("IN_PROGRESS"));
        asAdmin(get(RESULTS + "/sessions"), null).andExpect(jsonPath("$[0].id").value(link.id()))
                .andExpect(jsonPath("$[0].name").value("Ca thử")).andExpect(jsonPath("$[0].testTitle").value("Đề đầu vào"));
        asAdmin(get(RESULTS + "/" + plain.id()), null).andExpect(jsonPath("$.session").value(nullValue()))
                .andExpect(jsonPath("$.steps").doesNotExist());
        String code = state(t).at("/live/code").asText();
        asAdmin(get(RESULTS + "/" + t.id()), null).andExpect(jsonPath("$.examCode").value(code))
                .andExpect(jsonPath("$.steps[0].skill").value("SPEAKING")).andExpect(jsonPath("$.steps[0].status").value("CURRENT"))
                .andExpect(jsonPath("$.pendingSkills.length()").value(2));
        var seen = body(send(get(RESULTS + "/" + t.id()), withRole("TEACHER").accessToken()).andExpect(status().isOk()));
        assertFalse(seen.has("examCode"));
        walkTo(t, e, "");
        asAdmin(get(RESULTS + "?status=GRADING"), null).andExpect(jsonPath("$.data[0].id").value(t.id()));
        asAdmin(get(RESULTS + "/" + t.id()), null).andExpect(jsonPath("$.steps").doesNotExist());
        grade(t, "WRITING", 6.0);
        grade(t, "SPEAKING", 6.0);
        asAdmin(get(RESULTS + "?status=DONE&sessionId=" + link.id()), null).andExpect(jsonPath("$.data[0].overallBand").value(6.5));
        asAdmin(get(RESULTS + "?status=NEED_SESSION"), null).andExpect(status().isBadRequest());
    }

    @Test
    void cmsRulesForWritingSpeakingAndSkillTimes() throws Exception {
        var e = writingBank();
        String questions = CMS + "/banks/" + e.bank() + "/questions";
        var payload = Map.of("task", "t", "requiredWords", 10);
        assertEquals("WRITING", jdbc.queryForObject("select skill from questions where id = ?", String.class, e.writing()));
        asAdmin(MockMvcRequestBuilders.post(questions), Map.of("type", "WRITING", "prompt", "p", "payload", payload, "skill", "READING"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.details.skill").exists());
        asAdmin(MockMvcRequestBuilders.post(questions), Map.of("type", "SPEAKING", "prompt", "p", "skill", "READING"))
                .andExpect(status().isBadRequest());

        String bank = CMS + "/banks/" + e.bank();
        asAdmin(patch(bank), Map.of("skillTimeLimits", Map.of("READING", 90, "LISTENING", 60))).andExpect(status().isOk());
        asAdmin(patch(bank), Map.of("title", "Đổi tên")).andExpect(jsonPath("$.skillTimeLimits.LISTENING").value(60));
        // gửi bảng mới thì thay cả bảng
        asAdmin(patch(bank), Map.of("skillTimeLimits", Map.of("READING", 90))).andExpect(status().isOk())
                .andExpect(jsonPath("$.skillTimeLimits.READING").value(90))
                .andExpect(jsonPath("$.skillTimeLimits.LISTENING").doesNotExist());
        for (var bad : List.of(Map.of("READING", 0), Map.of("READING", 86401), Map.of("WRITING", 60), Map.of("SPEAKING", 60))) {
            asAdmin(patch(bank), Map.of("skillTimeLimits", bad)).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.error.details.skillTimeLimits").exists());
        }
        long cefr = body(asAdmin(MockMvcRequestBuilders.post(CMS + "/placement/banks"),
                Map.of("title", "CEFR", "timeLimitSec", 600, "kind", "CEFR"))).get("id").asLong();
        asAdmin(patch(CMS + "/banks/" + cefr), Map.of("skillTimeLimits", Map.of("READING", 60))).andExpect(status().isBadRequest());
        asAdmin(patch(CMS + "/banks/" + cefr), Map.of("writingTimeLimitSec", 120)).andExpect(status().isBadRequest());

        // đề có Nói không bắt buộc có Viết
        long noWriting = publishedBank();
        asAdmin(MockMvcRequestBuilders.post(CMS + "/banks/" + noWriting + "/questions"),
                Map.of("type", "SPEAKING", "prompt", "p", "payload", Map.of("part", 1, "prompt", "p"))).andExpect(status().isCreated());
        asAdmin(MockMvcRequestBuilders.post(CMS + "/placement/banks/" + noWriting + "/publish"), null).andExpect(status().isOk());
        assertEquals("SPEAKING", current(guest(noWriting, session(noWriting).token())));

        long only = body(asAdmin(MockMvcRequestBuilders.post(CMS + "/placement/banks"),
                Map.of("title", "Chỉ Viết", "timeLimitSec", 600))).get("id").asLong();
        asAdmin(MockMvcRequestBuilders.post(CMS + "/banks/" + only + "/questions"),
                Map.of("type", "WRITING", "prompt", "p", "payload", payload)).andExpect(status().isCreated());
        asAdmin(MockMvcRequestBuilders.post(CMS + "/placement/banks/" + only + "/publish"), null).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.details.questions").exists());
    }
}
