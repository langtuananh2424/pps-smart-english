package com.pps.smartenglish.placement;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pps.smartenglish.placement.service.PlacementGuestCleanupJob;
import com.pps.smartenglish.support.MutableClockConfig;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** D-268: đề CEFR đủ Nghe, Đọc, Viết, Nói qua ca thi và bảng CEFR chung. */
@Import(MutableClockConfig.class)
class PlacementCefrTest extends PlacementLiveFixtures {

    private static final String SHARED = CMS + "/placement/level-rules";

    @Autowired PlacementGuestCleanupJob job;

    @BeforeEach
    @AfterEach
    void clearShared() {
        jdbc.update("delete from placement_level_rules where bank_id is null");
        jdbc.update("delete from placement_level_courses");
    }

    @Test
    void cefrExamIsGradedByPercentAndKeepsItsLevels() throws Exception {
        var e = cefrBank();
        saveShared(shared("LISTENING", "READING", "WRITING", "SPEAKING")).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(12));
        saveOwn(e.bank(), List.of(rule("SPEAKING", 0, "A2"), rule("SPEAKING", 70, "B2"))).andExpect(status().isOk());
        publish(e.bank()).andExpect(status().isOk());

        var t = guest(e);
        walkTo(t, e, "");
        assertEquals("GRADING", stage(t));
        // các lớp test dùng chung DB: chỉ đếm trong ca của bài này
        String queue = ADMIN + "/grading?sessionId="
                + jdbc.queryForObject("select link_id from placement_attempts where id = ?", Long.class, t.id()) + "&status=";
        asAdmin(get(queue + "WAITING"), null).andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.data[0].kind").value("CEFR"));
        asAdmin(MockMvcRequestBuilders.post(grading(t) + "/claim"), null).andExpect(status().isOk())
                .andExpect(jsonPath("$.kind").value("CEFR"));
        for (var bad : List.of(Map.of("band", 6.0), Map.of("percent", 101), Map.of("percent", -1), Map.of("percent", 55.5))) {
            asAdmin(put(grading(t) + "/writing"), bad).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.error.details.percent").exists());
        }
        gradePercent(t, "writing", 55).andExpect(jsonPath("$.percent").value(55)).andExpect(jsonPath("$.level").value("B1"))
                .andExpect(jsonPath("$.band").value((Object) null));
        assertEquals("GRADING", stage(t));
        asAdmin(MockMvcRequestBuilders.post(grading(t) + "/speaking/claim"), null).andExpect(status().isOk());
        gradePercent(t, "speaking", 75).andExpect(jsonPath("$.speaking.percent").value(75))
                .andExpect(jsonPath("$.speaking.level").value("B2"));

        assertEquals("DONE", stage(t));
        var result = state(t).get("result");
        assertEquals("C1", result.at("/skills/READING/level").asText());
        assertEquals("B1", result.at("/manualSkills/WRITING/level").asText());
        assertEquals(75, result.at("/manualSkills/SPEAKING/percent").asInt());
        assertEquals("B2", result.get("overallLevel").asText()); // (C1 + C1 + B1 + B2) / 4
        assertEquals(0, result.get("pendingSkills").size());
        asAdmin(get(queue + "GRADED"), null).andExpect(jsonPath("$.total").value(2));
        asAdmin(get(queue + "CLAIMED"), null).andExpect(jsonPath("$.total").value(0));

        // sửa bảng sau không đổi điểm cũ; chấm lại thì theo bảng hiện hành
        var changed = new ArrayList<>(shared("LISTENING", "READING", "SPEAKING"));
        changed.add(rule("WRITING", 0, "C2"));
        saveShared(changed).andExpect(status().isOk());
        assertEquals("B1", state(t).at("/result/manualSkills/WRITING/level").asText());
        gradePercent(t, "writing", 55).andExpect(jsonPath("$.level").value("C2"));

        // bài khách không còn dấu vết nào ngoài điểm đã chấm thì job vẫn giữ
        jdbc.update("update placement_steps set draft = null, answers = null, finished_at = null where attempt_id = ?", t.id());
        jdbc.update("update placement_attempts set draft_answers = null, answers = null, started_at = now() - interval '30 days'"
                + " where id = ?", t.id());
        job.tick();
        assertEquals(1, count("select count(*) from placement_attempts where id = ?", t.id()));
    }

    @Test
    void pendingCefrAttemptRecommendsFromAutoGradedSkills() throws Exception {
        var e = cefrBank();
        saveShared(shared("LISTENING", "READING")).andExpect(status().isOk());
        publish(e.bank()).andExpect(status().isOk());
        String slug = "cefr-" + UUID.randomUUID();
        long course = jdbc.queryForObject("insert into courses (slug, title, status) values (?, 'C1', 'PUBLISHED') returning id",
                Long.class, slug);
        jdbc.update("insert into placement_level_courses (level, course_id) values ('C1', ?)", course);
        var u = register(newEmail(), PASSWORD);
        var started = body(send(MockMvcRequestBuilders.post(PL).header("X-Real-IP", newIp())
                .contentType("application/json").content(json.writeValueAsString(startBody(e.bank(), session(e.bank()).token()))),
                u.accessToken()).andExpect(status().isCreated()));
        var t = new Taker(started.get("attemptId").asLong(), null, u.accessToken());
        walkTo(t, e, "");
        var result = state(t).get("result");
        assertEquals(course, result.at("/recommendedCourse/courseId").asLong());
        assertEquals(true, result.get("overallLevel").isNull());
    }

    @Test
    void sharedTableGuardsPublishing() throws Exception {
        var e = cefrBank();
        saveOwn(e.bank(), List.of(rule("READING", 0, "A1"))).andExpect(status().isOk());
        publish(e.bank()).andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.details.levelRules").exists());
        saveShared(shared("LISTENING", "WRITING")).andExpect(status().isOk());
        publish(e.bank()).andExpect(status().isBadRequest()); // còn thiếu SPEAKING
        saveShared(shared("LISTENING", "READING", "WRITING", "SPEAKING")).andExpect(status().isOk());
        publish(e.bank()).andExpect(status().isOk());

        saveShared(shared("LISTENING", "WRITING")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("placement_level_rules_in_use"));
        asAdmin(get(SHARED), null).andExpect(jsonPath("$.length()").value(12));
        saveShared(shared("LISTENING", "WRITING", "SPEAKING")).andExpect(status().isOk()); // READING đã có bảng riêng
        var u = register(newEmail(), PASSWORD);
        send(get(SHARED), u.accessToken()).andExpect(status().isForbidden());
    }

    private Exam cefrBank() throws Exception {
        long bank = body(asAdmin(MockMvcRequestBuilders.post(CMS + "/placement/banks"),
                Map.of("title", "Đề CEFR", "timeLimitSec", 600, "kind", "CEFR")).andExpect(status().isCreated())).get("id").asLong();
        long reading = choice(bank, "READING");
        long listening = choice(bank, "LISTENING");
        return withSpeaking(withWriting(new Exam(bank, reading, listening, 0, 0)));
    }

    private long choice(long bank, String skill) throws Exception {
        return question(bank, Map.of("type", "CHOICE_ONE", "prompt", "Câu " + skill, "skill", skill, "choices",
                List.of(Map.of("label", "A", "content", "Sai", "isCorrect", false),
                        Map.of("label", "B", "content", "Đúng", "isCorrect", true))));
    }

    private static List<Map<String, Object>> shared(String... skills) {
        var rows = new ArrayList<Map<String, Object>>();
        for (String skill : skills) {
            rows.add(rule(skill, 0, "A1"));
            rows.add(rule(skill, 50, "B1"));
            rows.add(rule(skill, 80, "C1"));
        }
        return rows;
    }

    private static Map<String, Object> rule(String skill, int percent, String level) {
        return Map.of("skill", skill, "minPercent", percent, "level", level);
    }

    private ResultActions saveShared(List<?> rules) throws Exception {
        return asAdmin(put(SHARED), Map.of("rules", rules));
    }

    private ResultActions saveOwn(long bank, List<?> rules) throws Exception {
        return asAdmin(put(CMS + "/placement/banks/" + bank + "/level-rules"), Map.of("rules", rules));
    }

    private ResultActions publish(long bank) throws Exception {
        return asAdmin(MockMvcRequestBuilders.post(CMS + "/placement/banks/" + bank + "/publish"), null);
    }

    private ResultActions gradePercent(Taker t, String skill, int percent) throws Exception {
        return asAdmin(put(grading(t) + "/" + skill), Map.of("percent", percent)).andExpect(status().isOk());
    }
}
