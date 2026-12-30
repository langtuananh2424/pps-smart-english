package com.pps.smartenglish.placement;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.placement.service.PlacementTimeoutJob;
import com.pps.smartenglish.support.MutableClockConfig;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** Tester, D-269: ca chọn kỹ năng ghép với CEFR, hàng chấm, tự nộp, đề đổi sau khi lưu ca, kết quả của tôi, quyền. */
@Import(MutableClockConfig.class)
class PlacementSessionSkillsTesterTest extends PlacementLiveFixtures {

    private static final String SESSIONS = ADMIN + "/sessions";
    private static final String LEVEL_COURSES = CMS + "/placement/level-courses";

    @Autowired PlacementTimeoutJob timeoutJob;

    @AfterEach
    void clearLevelCourses() {
        jdbc.update("delete from placement_level_courses");
    }

    // ---- CEFR ----

    @Test
    void cefrPartialHasNoOverallLevelAndSuggestsByGradedSkills() throws Exception {
        var e = cefrBank();
        long b2 = course(null);
        long c1 = course(null);
        asAdmin(put(LEVEL_COURSES), Map.of("courses", List.of(Map.of("level", "B2", "courseId", b2), Map.of("level", "C1", "courseId", c1))))
                .andExpect(status().isOk());
        var u = register(newEmail(), PASSWORD);

        var auto = start(e, List.of("READING"), u);
        walkTo(auto, e, "");
        var result = state(auto).get("result");
        assertEquals("DONE", stage(auto));
        assertEquals("B2", result.at("/skills/READING/level").asText());
        assertPartialWithoutOverall(result);
        assertEquals(b2, result.at("/recommendedCourse/courseId").asLong());

        var manual = start(e, List.of("WRITING", "SPEAKING"), u);
        walkTo(manual, e, "");
        assertTrue(state(manual).at("/result/recommendedCourse").isNull(), "chưa có điểm thì không gợi ý");
        percent(manual, "WRITING", 90); // C1
        assertEquals("GRADING", stage(manual));
        assertEquals(c1, state(manual).at("/result/recommendedCourse/courseId").asLong());
        percent(manual, "SPEAKING", 50); // B1: trung bình C1 và B1 là B2
        assertEquals("DONE", stage(manual));
        assertPartialWithoutOverall(state(manual).get("result"));
        assertEquals(b2, state(manual).at("/result/recommendedCourse/courseId").asLong());
        percent(manual, "SPEAKING", 90); // chấm lại
        assertPartialWithoutOverall(state(manual).get("result"));
        assertEquals(c1, state(manual).at("/result/recommendedCourse/courseId").asLong());
        assertEquals(0, count("select count(*) from placement_attempts where bank_id = ? and (overall_level is not null or overall_band is not null)", e.bank()));
    }

    @Test
    void guestNeverSeesASuggestedCourseInAnyResponse() throws Exception {
        var e = fullBank();
        course("0,9");
        var t = guest(e.bank(), session(e.bank(), Map.of("skills", List.of("READING", "WRITING", "SPEAKING"))).token());
        var seen = new ArrayList<JsonNode>();
        seen.add(body(finishSpeaking(t).andExpect(status().isOk())));
        start(t, "READING").andExpect(status().isOk());
        seen.add(body(submit(t, "READING", right(e.reading())).andExpect(status().isOk())));
        start(t, "WRITING").andExpect(status().isOk());
        seen.add(body(submit(t, "WRITING", texts(e, "Bài viết")).andExpect(status().isOk())));
        seen.add(state(t));
        grade(t, "WRITING", 6);
        seen.add(state(t));
        grade(t, "SPEAKING", 7);
        seen.add(state(t));
        for (var s : seen) {
            var course = s.at("/result/recommendedCourse");
            assertTrue(course.isMissingNode() || course.isNull(), s.toString());
        }
        assertPartialWithoutOverall(seen.getLast().get("result"));
    }

    // ---- hàng chấm, chấm lại, tự nộp ----

    @Test
    void queueHoldsOnlyChosenSkillAndRegradingNeverCreatesAnOverall() throws Exception {
        var e = fullBank();
        var u = register(newEmail(), PASSWORD);
        var link = session(e.bank(), Map.of("skills", List.of("LISTENING", "WRITING")));
        var t = start(e, link, u);
        walkTo(t, e, "");
        asAdmin(get(ADMIN + "/grading?sessionId=" + link.id()), null).andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1)).andExpect(jsonPath("$.data[0].skill").value("WRITING"));
        asAdmin(MockMvcRequestBuilders.post(grading(t) + "/speaking/claim"), null).andExpect(status().isNotFound());
        speakingPaper(t).andExpect(status().isConflict());

        grade(t, "WRITING", 6);
        grade(t, "WRITING", 8.5);
        assertEquals("DONE", stage(t));
        assertPartialWithoutOverall(state(t).get("result"));
        assertEquals(8.5, state(t).at("/result/manualSkills/WRITING/band").asDouble());
        send(get("/api/me/recommendation"), u.accessToken()).andExpect(status().isOk()).andExpect(jsonPath("$.reason").value("NO_PLACEMENT"));
    }

    @Test
    void timeoutJobFinishesAPartialAttemptWithoutOverall() throws Exception {
        var e = fullBank();
        var t = guest(e.bank(), session(e.bank(), Map.of("skills", List.of("LISTENING", "WRITING"))).token());
        start(t, "LISTENING").andExpect(status().isOk());
        draft(t, "LISTENING", right(e.listening())).andExpect(status().isOk());
        clock.set(Instant.now().plusSeconds(4 * 3600));
        timeoutJob.tick();
        assertEquals("WRITING", current(t));
        start(t, "WRITING").andExpect(status().isOk());
        clock.set(Instant.now().plusSeconds(8 * 3600));
        timeoutJob.tick();
        assertEquals(1, count("select count(*) from placement_attempts where id = ? and submitted_at is not null and partial"
                + " and overall_band is null", t.id()));
        assertEquals("GRADING", stage(t));
        assertEquals(7.0, state(t).at("/result/skills/LISTENING/band").asDouble());
        grade(t, "WRITING", 5);
        assertPartialWithoutOverall(state(t).get("result"));
    }

    // ---- đề đổi sau khi lưu ca ----

    @Test
    void skillAddedLaterJoinsOnlyTheFullSession() throws Exception {
        var e = writingBank(); // Đọc, Viết
        var full = session(e.bank(), Map.of("maxUses", 0, "skills", List.of("WRITING", "READING")));
        var chosen = session(e.bank(), Map.of("maxUses", 0, "skills", List.of("READING")));
        var both = withSpeaking(e);
        assertEquals(List.of("SPEAKING", "READING", "WRITING"), preview(full));
        assertEquals(List.of("READING"), preview(chosen));

        var a = guest(e.bank(), full.token());
        var b = guest(e.bank(), chosen.token());
        assertEquals(List.of("SPEAKING", "READING", "WRITING"), steps(a));
        assertEquals(List.of("READING"), steps(b));
        walkTo(a, both, "");
        grade(a, "WRITING", 6);
        grade(a, "SPEAKING", 6);
        assertFalse(state(a).at("/result/partial").asBoolean());
        assertFalse(state(a).at("/result/overallBand").isNull());
    }

    @Test
    void startingWhenTheOnlyChosenSkillIsGoneDoesNotUseThePlace() throws Exception {
        var link = sessionWithoutQuestions();
        post(PL, startBody(link.bank(), link.link().token()), newIp()).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("placement_link_invalid"));
        assertEquals(0, jdbc.queryForObject("select used_count from placement_links where id = ?", Integer.class, link.link().id()));
        assertEquals(0, count("select count(*) from placement_attempts where bank_id = ?", link.bank()));
    }

    @Test
    void previewWhenTheOnlyChosenSkillIsGoneSaysTheLinkIsUnusable() throws Exception {
        var link = sessionWithoutQuestions();
        post("/api/placement/links/resolve", Map.of("token", link.link().token()), newIp()).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("placement_link_invalid"));
    }

    @Test
    void sessionOrderAppliesToChosenSkillsOnly() throws Exception {
        var e = fullBank();
        var link = session(e.bank(), Map.of("maxUses", 0, "skillOrder", List.of("WRITING", "LISTENING", "SPEAKING", "READING"),
                "skills", List.of("READING", "SPEAKING", "WRITING")));
        assertEquals(List.of("WRITING", "SPEAKING", "READING"), preview(link));
        // thứ tự thiếu kỹ năng được chọn: xếp sau cùng, không mất phần
        asAdmin(put(SESSIONS + "/" + link.id()), Map.of("name", "x", "skillOrder", List.of("SPEAKING"))).andExpect(status().isOk());
        assertEquals(List.of("SPEAKING", "READING", "WRITING"), preview(link));
    }

    // ---- kết quả của tôi ----

    @Test
    void myPlacementKeepsTheNewestFullAndTheNewestPartialOfATest() throws Exception {
        var e = writingBank();
        var u = register(newEmail(), PASSWORD);
        var full = session(e.bank(), Map.of("maxUses", 0));
        var part = session(e.bank(), Map.of("maxUses", 0, "skills", List.of("READING")));
        var ids = new ArrayList<Long>();
        for (var link : List.of(full, part, part, full)) {
            var t = start(e, link, u);
            walkTo(t, e, "");
            if (link == full) {
                grade(t, "WRITING", 5);
            }
            ids.add(t.id());
        }
        // lượt qua ca không tính vào số lần làm lại của đường mặc định
        send(MockMvcRequestBuilders.post(PL).header("X-Real-IP", newIp()).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(startBody(e.bank(), null))), u.accessToken()).andExpect(status().isCreated());
        send(get("/api/me/placement"), u.accessToken()).andExpect(status().isOk())
                .andExpect(jsonPath("$.results.length()").value(2))
                .andExpect(jsonPath("$.result.attemptId").value(ids.get(3)))
                .andExpect(jsonPath("$.results[0].attemptId").value(ids.get(3)))
                .andExpect(jsonPath("$.results[1].attemptId").value(ids.get(2)));
        send(get("/api/me/placement"), register(newEmail(), PASSWORD).accessToken()).andExpect(jsonPath("$.results.length()").value(0));
    }

    // ---- quyền, nhật ký ----

    @Test
    void onlyManagersChangeSkillsAndTheAuditHidesSecrets() throws Exception {
        var e = fullBank();
        var link = session(e.bank(), Map.of("roomUrl", ROOM));
        String one = SESSIONS + "/" + link.id();
        var change = Map.of("name", "Đổi", "skills", List.of("READING"));
        mvc.perform(put(one).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(change))).andExpect(status().isUnauthorized());
        var teacher = withRole("TEACHER");
        for (var who : List.of(register(newEmail(), PASSWORD), teacher, withRole("SUPPORT"))) {
            call(put(one), who, change).andExpect(status().isForbidden());
            var create = sessionBody(e.bank());
            create.put("skills", List.of("READING"));
            call(MockMvcRequestBuilders.post(SESSIONS), who, create).andExpect(status().isForbidden());
        }
        // giáo viên đổi được link phòng, không kèm được kỹ năng
        call(patch(one + "/room"), teacher, Map.of("roomUrl", ROOM, "skills", List.of("READING"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.skills").value((Object) null)).andExpect(jsonPath("$.url").value((Object) null));
        asAdmin(put(one), change).andExpect(status().isOk());
        var log = jdbc.queryForMap("select before_value::text b, after_value::text a from audit_logs where action = 'UPDATE'"
                + " and target_type = 'PLACEMENT_SESSION' and target_id = ?", String.valueOf(link.id()));
        assertTrue(json.readTree((String) log.get("b")).get("skills").isNull());
        assertEquals("[\"READING\"]", json.readTree((String) log.get("a")).get("skills").toString());
        assertFalse(log.toString().contains(link.token()) || log.toString().contains(ROOM));

        String bad = asAdmin(put(one), Map.of("name", "Đổi", "skills", List.of("<script>' OR 1=1 --"))).andExpect(status().isBadRequest())
                .andReturn().getResponse().getContentAsString();
        assertFalse(bad.contains("script") || bad.contains(link.token()) || bad.contains("Exception"), bad);
        asAdmin(put(one), Map.of("name", "Đổi", "skills", List.of("READING", "READING", "READING", "READING", "READING", "READING")))
                .andExpect(status().isBadRequest());
        assertEquals("READING", jdbc.queryForObject("select skills from placement_links where id = ?", String.class, link.id()));
    }

    private record Emptied(long bank, Link link) {}

    /** Ca chỉ chọn Viết rồi câu Viết duy nhất bị lưu trữ; đề vẫn xuất bản vì còn câu Đọc. */
    private Emptied sessionWithoutQuestions() throws Exception {
        var e = writingBank();
        var link = session(e.bank(), Map.of("maxUses", 1, "skills", List.of("WRITING")));
        asAdmin(delete(CMS + "/questions/" + e.writing()), null).andExpect(status().is2xxSuccessful());
        return new Emptied(e.bank(), link);
    }

    private static void assertPartialWithoutOverall(JsonNode result) {
        assertTrue(result.get("partial").asBoolean(), result.toString());
        assertTrue(result.get("overallBand").isNull() && result.get("overallLevel").isNull(), result.toString());
    }

    private Exam cefrBank() throws Exception {
        long bank = body(asAdmin(MockMvcRequestBuilders.post(CMS + "/placement/banks"),
                Map.of("title", "Đề CEFR", "timeLimitSec", 600, "kind", "CEFR")).andExpect(status().isCreated())).get("id").asLong();
        long reading = question(bank, Map.of("type", "CHOICE_ONE", "prompt", "Câu đọc", "skill", "READING", "choices",
                List.of(Map.of("label", "A", "content", "Sai", "isCorrect", false), Map.of("label", "B", "content", "Đúng", "isCorrect", true))));
        var e = withSpeaking(withWriting(new Exam(bank, reading, 0, 0, 0)));
        var rules = Stream.of("READING", "WRITING", "SPEAKING").flatMap(s -> Stream.of(
                Map.of("skill", s, "minPercent", 0, "level", "A1"), Map.of("skill", s, "minPercent", 50, "level", "B1"),
                Map.of("skill", s, "minPercent", 80, "level", s.equals("READING") ? "B2" : "C1"))).toList();
        asAdmin(put(CMS + "/placement/banks/" + bank + "/level-rules"), Map.of("rules", rules)).andExpect(status().isOk());
        asAdmin(MockMvcRequestBuilders.post(CMS + "/placement/banks/" + bank + "/publish"), null).andExpect(status().isOk());
        return e;
    }

    /** band: "từ,tới"; null = không có dải. */
    private long course(String band) {
        var range = band == null ? new Integer[2] : Stream.of(band.split(",")).map(Integer::valueOf).toArray(Integer[]::new);
        return jdbc.queryForObject("insert into courses (slug, title, status, band_from, band_to) values (?, 'Khóa', 'PUBLISHED', ?, ?) returning id",
                Long.class, "skills-" + UUID.randomUUID(), range[0], range[1]);
    }

    private void percent(Taker t, String skill, int percent) throws Exception {
        asAdmin(MockMvcRequestBuilders.post(grading(t) + (skill.equals("SPEAKING") ? "/speaking" : "") + "/claim"), null).andExpect(status().isOk());
        asAdmin(put(grading(t) + "/" + skill.toLowerCase()), Map.of("percent", percent)).andExpect(status().isOk());
    }

    private Taker start(Exam e, List<String> skills, Account u) throws Exception {
        return start(e, session(e.bank(), Map.of("skills", skills)), u);
    }

    private Taker start(Exam e, Link link, Account u) throws Exception {
        var started = body(send(MockMvcRequestBuilders.post(PL).header("X-Real-IP", newIp()).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(startBody(e.bank(), link.token()))), u.accessToken()).andExpect(status().isCreated()));
        return new Taker(started.get("attemptId").asLong(), null, u.accessToken());
    }

    private ResultActions call(MockHttpServletRequestBuilder req, Account who, Object body) throws Exception {
        return send(req.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)), who.accessToken());
    }

    private List<String> preview(Link link) throws Exception {
        return names(body(post("/api/placement/links/resolve", Map.of("token", link.token()), newIp()).andExpect(status().isOk())).get("steps"));
    }

    private List<String> steps(Taker t) throws Exception {
        return names(state(t).at("/live/steps"));
    }

    private static List<String> names(JsonNode steps) {
        var out = new ArrayList<String>();
        steps.forEach(s -> out.add(s.get("skill").asText()));
        return out;
    }
}
