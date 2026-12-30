package com.pps.smartenglish.placement;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.support.MutableClockConfig;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** D-269: ca thi chọn kỹ năng. */
@Import(MutableClockConfig.class)
class PlacementSessionSkillsTest extends PlacementLiveFixtures {

    private static final String SESSIONS = ADMIN + "/sessions";

    @Test
    void sessionKeepsChosenSkillsAndRejectsBadOnes() throws Exception {
        var e = fullBank();
        var link = session(e.bank(), Map.of("skills", List.of("READING", "LISTENING", "GRAMMAR"))); // đề không có Ngữ pháp
        String one = SESSIONS + "/" + link.id();
        assertEquals(List.of("LISTENING", "READING"), skills(body(asAdmin(get(one), null))));
        asAdmin(put(one), Map.of("name", "Đổi")).andExpect(status().isOk()).andExpect(jsonPath("$.skills.length()").value(2));
        for (var bad : List.of(List.of(), List.of("GRAMMAR"), List.of("READING", "READING"), List.of("READING", "X"))) {
            asAdmin(put(one), Map.of("name", "Đổi", "skills", bad)).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.error.details.skills").exists());
        }
        var req = sessionBody(e.bank());
        req.put("skills", java.util.Arrays.asList("READING", null));
        asAdmin(MockMvcRequestBuilders.post(SESSIONS), req).andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.details.skills").exists());
        asAdmin(put(one), Map.of("name", "Đổi", "skills", List.of("SPEAKING", "WRITING", "READING", "LISTENING")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.skills").value((Object) null));
    }

    @Test
    void autoGradedOnlySessionHasNoOverallAndKeepsOldBand() throws Exception {
        var e = fullBank();
        long course = course();
        var u = register(newEmail(), PASSWORD);
        var full = start(e.bank(), session(e.bank()).token(), u);
        walkTo(full, e, "");
        grade(full, "WRITING", 6.0);
        grade(full, "SPEAKING", 6.0);
        var done = state(full).get("result");
        assertTrue(!done.get("overallBand").isNull() && !done.get("partial").asBoolean());
        var before = body(send(get("/api/me/recommendation"), u.accessToken()));

        var link = session(e.bank(), Map.of("maxUses", 0, "skills", List.of("LISTENING", "READING")));
        var t = start(e.bank(), link.token(), u);
        assertEquals(2, state(t).at("/live/steps").size());
        // sửa ca không đổi lượt đang làm
        asAdmin(put(SESSIONS + "/" + link.id()), Map.of("name", "Đổi", "skills", List.of("WRITING"))).andExpect(status().isOk());
        assertEquals(2, state(t).at("/live/steps").size());
        walkTo(t, e, "");
        assertEquals("DONE", stage(t));
        var result = state(t).get("result");
        assertTrue(result.get("partial").asBoolean());
        assertTrue(result.get("overallBand").isNull());
        assertTrue(result.get("overallLevel").isNull());
        assertEquals(course, result.at("/recommendedCourse/courseId").asLong());
        assertEquals(before, body(send(get("/api/me/recommendation"), u.accessToken())));
        // lượt thiếu kỹ năng không che lượt đủ của cùng đề
        send(get("/api/me/placement"), u.accessToken()).andExpect(status().isOk())
                .andExpect(jsonPath("$.results.length()").value(2))
                .andExpect(jsonPath("$.results[0].partial").value(true))
                .andExpect(jsonPath("$.results[1].overallBand").value(done.get("overallBand").asDouble()));
        asAdmin(get(ADMIN + "/results/" + t.id()), null).andExpect(jsonPath("$.partial").value(true))
                .andExpect(jsonPath("$.overallBand").value((Object) null));
    }

    @Test
    void manualOnlySessionRecommendsOnlyAfterGrading() throws Exception {
        var e = fullBank();
        long course = course();
        var u = register(newEmail(), PASSWORD);
        var t = start(e.bank(), session(e.bank(), Map.of("skills", List.of("WRITING", "SPEAKING"))).token(), u);
        walkTo(t, e, "");
        assertEquals("GRADING", stage(t));
        assertTrue(state(t).at("/result/recommendedCourse").isNull());
        grade(t, "WRITING", 8.0);
        grade(t, "SPEAKING", 8.0);
        assertEquals("DONE", stage(t));
        var result = state(t).get("result");
        assertTrue(result.get("partial").asBoolean() && result.get("overallBand").isNull());
        assertEquals(course, result.at("/recommendedCourse/courseId").asLong());
    }

    private Taker start(long bank, String linkToken, Account u) throws Exception {
        var started = body(send(MockMvcRequestBuilders.post(PL).header("X-Real-IP", newIp()).contentType("application/json")
                .content(json.writeValueAsString(startBody(bank, linkToken))), u.accessToken()).andExpect(status().isCreated()));
        return new Taker(started.get("attemptId").asLong(), null, u.accessToken());
    }

    /** Một khóa duy nhất có dải band, phủ mọi band: DB dùng chung giữa các lớp test. */
    private long course() {
        jdbc.update("update courses set band_from = null, band_to = null");
        return jdbc.queryForObject("insert into courses (slug, title, status, band_from, band_to)"
                + " values (?, 'Khóa', 'PUBLISHED', 0, 9) returning id", Long.class, "skills-" + UUID.randomUUID());
    }
    private static List<String> skills(JsonNode row) {
        var out = new ArrayList<String>();
        row.get("skills").forEach(s -> out.add(s.asText()));
        return out;
    }
}
