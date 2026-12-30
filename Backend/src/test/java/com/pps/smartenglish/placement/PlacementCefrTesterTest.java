package com.pps.smartenglish.placement;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pps.smartenglish.support.MutableClockConfig;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** Tester, D-268: điểm ghép giữa bảng CEFR chung, bảng riêng, xuất bản, nhập hàng loạt và chấm %. */
@Import(MutableClockConfig.class)
class PlacementCefrTesterTest extends PlacementLiveFixtures {

    private static final String SHARED = CMS + "/placement/level-rules";

    @BeforeEach
    @AfterEach
    void clearShared() {
        jdbc.update("update question_banks set status = 'DRAFT' where purpose = 'PLACEMENT'");
        jdbc.update("delete from placement_level_rules where bank_id is null");
    }

    // ---- đề đang xuất bản luôn phải đủ mốc (D-268 mục 4) ----

    @Test
    void publishedExamCannotDropAnOwnRuleThatTheSharedTableLacks() throws Exception {
        long bank = bank("READING", "LISTENING");
        own(bank, "READING", "LISTENING").andExpect(status().isOk());
        publish(bank).andExpect(status().isOk());

        own(bank, "READING").andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("placement_published_invalid"));
        assertEquals(2, count("select count(*) from placement_level_rules where bank_id = ?", bank));

        shared("LISTENING").andExpect(status().isOk());
        own(bank, "READING").andExpect(status().isOk()); // LISTENING đã có ở bảng chung
    }

    @Test
    void manualQuestionsCannotEnterAPublishedExamWithoutTheirRules() throws Exception {
        long bank = bank("READING");
        own(bank, "READING").andExpect(status().isOk());
        publish(bank).andExpect(status().isOk());

        var writing = Map.of("type", "WRITING", "prompt", "Đề viết", "payload", Map.of("task", "Describe", "requiredWords", 150));
        asAdmin(MockMvcRequestBuilders.post(CMS + "/banks/" + bank + "/questions"), writing).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("placement_published_invalid"));
        importRows(bank).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("placement_published_invalid"));
        assertEquals(1, count("select count(*) from questions where bank_id = ?", bank));

        shared("WRITING", "SPEAKING").andExpect(status().isOk());
        importRows(bank).andExpect(status().isCreated());
        assertEquals(List.of("READING", "SPEAKING", "WRITING"),
                jdbc.queryForList("select skill from questions where bank_id = ? order by skill", String.class, bank));
        shared("WRITING").andExpect(status().isConflict());
    }

    @Test
    void publishAndSharedRemovalRacingNeverLeaveAPublishedExamIncomplete() throws Exception {
        long bank = bank("READING", "LISTENING");
        own(bank, "READING").andExpect(status().isOk());
        for (int round = 0; round < 10; round++) {
            jdbc.update("update question_banks set status = 'DRAFT' where id = ?", bank);
            shared("LISTENING").andExpect(status().isOk());
            var codes = parallel(List.of(() -> code(publish(bank)), () -> code(shared())));
            boolean published = count("select count(*) from question_banks where id = ? and status = 'PUBLISHED'", bank) == 1;
            assertEquals(published ? List.of(200, 409) : List.of(400, 200), codes);
            assertEquals(published ? 1 : 0, count("select count(*) from placement_level_rules where bank_id is null"));
        }
    }

    // ---- chấm ----

    @Test
    void allGradedWithOneUnmappedSkillIsDoneWithoutOverallLevel() throws Exception {
        var e = withSpeaking(withWriting(exam()));
        shared("READING", "WRITING").andExpect(status().isOk()); // SPEAKING chưa có mốc
        publish(e.bank()).andExpect(status().isOk());
        var t = guest(e);
        walkTo(t, e, "");
        gradePercent(t, "", "writing", 40);
        gradePercent(t, "/speaking", "speaking", 0);

        assertEquals("DONE", stage(t));
        var result = state(t).get("result");
        assertTrue(result.get("overallLevel").isNull());
        assertTrue(result.get("overallBand").isNull());
        assertEquals(0, result.get("pendingSkills").size());
        assertEquals(0, result.at("/manualSkills/SPEAKING/percent").asInt(-1));
        assertTrue(result.at("/manualSkills/SPEAKING/level").isNull());
        assertEquals("A1", result.at("/manualSkills/WRITING/level").asText());
        asAdmin(get(ADMIN + "/results/" + t.id()), null).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("DONE"));
    }

    @Test
    void eachScaleOnlyAcceptsItsOwnScore() throws Exception {
        var e = writingBank();
        var t = guest(e);
        walkTo(t, e, "");
        asAdmin(MockMvcRequestBuilders.post(grading(t) + "/claim"), null).andExpect(status().isOk());
        asAdmin(put(grading(t) + "/writing"), Map.of("percent", 80)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.details.band").exists());
        asAdmin(put(grading(t) + "/writing"), Map.of("band", 6.5, "percent", 80)).andExpect(status().isOk())
                .andExpect(jsonPath("$.band").value(6.5)).andExpect(jsonPath("$.percent").value((Object) null))
                .andExpect(jsonPath("$.level").value((Object) null));
    }

    // ---- lộ dữ liệu, phân quyền ----

    @Test
    void publicCefrPathNeverShowsManualPartsOrAnswers() throws Exception {
        var e = withSpeaking(withWriting(exam()));
        publish(e.bank()).andExpect(status().isOk());
        var open = guest(e.bank(), null);
        var live = guest(e);
        for (var t : List.of(open, live)) {
            String seen = state(t).toString();
            for (String secret : List.of(SECRET_PROMPT, SECRET_PASSAGE, "isCorrect")) {
                assertFalse(seen.contains(secret), secret);
            }
        }
        assertFalse(state(open).toString().contains(SPEAK_PROMPT));
        as(new Taker(live.id(), open.token(), null), get(url(live, "")), null).andExpect(status().isForbidden());
    }

    @Test
    void onlyManagersTouchTheSharedTableAndOnlyGradersGrade() throws Exception {
        shared("READING").andExpect(status().isOk());
        String rules = json.writeValueAsString(Map.of("rules", List.of()));
        mvc.perform(get(SHARED)).andExpect(status().isUnauthorized());
        mvc.perform(put(SHARED).contentType(MediaType.APPLICATION_JSON).content(rules)).andExpect(status().isUnauthorized());
        for (var who : List.of(register(newEmail(), PASSWORD), withRole("TEACHER"))) {
            send(get(SHARED), who.accessToken()).andExpect(status().isForbidden());
            send(put(SHARED).contentType(MediaType.APPLICATION_JSON).content(rules), who.accessToken()).andExpect(status().isForbidden());
        }
        assertEquals(1, count("select count(*) from placement_level_rules where bank_id is null"));

        var e = withWriting(exam());
        publish(e.bank()).andExpect(status().isOk());
        var t = guest(e);
        walkTo(t, e, "");
        String percent = json.writeValueAsString(Map.of("percent", 100));
        send(put(grading(t) + "/writing").contentType(MediaType.APPLICATION_JSON).content(percent),
                register(newEmail(), PASSWORD).accessToken()).andExpect(status().isForbidden());
        // giáo viên chưa nhận bài thì không ghi được điểm
        send(put(grading(t) + "/writing").contentType(MediaType.APPLICATION_JSON).content(percent),
                withRole("TEACHER").accessToken()).andExpect(status().isConflict());
        assertEquals(0, count("select count(*) from placement_manual_grades where attempt_id = ? and graded_at is not null", t.id()));
    }

    private Exam exam() throws Exception {
        long bank = bank("READING");
        return new Exam(bank, jdbc.queryForObject("select id from questions where bank_id = ?", Long.class, bank), 0, 0, 0);
    }

    private long bank(String... skills) throws Exception {
        long bank = body(asAdmin(MockMvcRequestBuilders.post(CMS + "/placement/banks"),
                Map.of("title", "Đề CEFR", "timeLimitSec", 600, "kind", "CEFR")).andExpect(status().isCreated())).get("id").asLong();
        for (String skill : skills) {
            question(bank, Map.of("type", "CHOICE_ONE", "prompt", "Câu " + skill, "skill", skill, "choices",
                    List.of(Map.of("label", "A", "content", "Sai", "isCorrect", false), Map.of("label", "B", "content", "Đúng", "isCorrect", true))));
        }
        return bank;
    }

    /** Một mốc 0% ra A1 cho mỗi kỹ năng. */
    private static Map<String, Object> rules(String... skills) {
        return Map.of("rules", Stream.of(skills).map(s -> Map.of("skill", s, "minPercent", 0, "level", "A1")).toList());
    }

    private ResultActions shared(String... skills) throws Exception {
        return asAdmin(put(SHARED), rules(skills));
    }

    private ResultActions own(long bank, String... skills) throws Exception {
        return asAdmin(put(CMS + "/placement/banks/" + bank + "/level-rules"), rules(skills));
    }

    private ResultActions publish(long bank) throws Exception {
        return asAdmin(MockMvcRequestBuilders.post(CMS + "/placement/banks/" + bank + "/publish"), null);
    }

    private ResultActions importRows(long bank) throws Exception {
        return asAdmin(MockMvcRequestBuilders.post(CMS + "/banks/" + bank + "/imports"), Map.of("source", "EXCEL", "mode", "ALL_OR_NOTHING", "rows", List.of(
                Map.of("line", 2, "question", Map.of("type", "WRITING", "prompt", "Viết", "payload", Map.of("task", "Describe", "requiredWords", 150))),
                Map.of("line", 3, "question", Map.of("type", "SPEAKING", "prompt", "Nói", "payload",
                        Map.of("part", 2, "prompt", "Nói", "cueCard", List.of("a")))))));
    }

    private void gradePercent(Taker t, String claim, String skill, int percent) throws Exception {
        asAdmin(MockMvcRequestBuilders.post(grading(t) + claim + "/claim"), null).andExpect(status().isOk());
        asAdmin(put(grading(t) + "/" + skill), Map.of("percent", percent)).andExpect(status().isOk());
    }
}
