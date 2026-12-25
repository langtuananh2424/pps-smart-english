package com.pps.smartenglish.lms;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.ai.AiTestSupport;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** FR-LMS-05: bài học theo bước, soạn ở CMS và học. */
class LessonStepsTest extends AiTestSupport {

    private static final String CMS = "/api/admin/cms";

    private Account admin;
    private long course;
    private long level;
    private long topic;

    @BeforeEach
    void setUp() throws Exception {
        var u = register(newEmail(), PASSWORD);
        jdbc.update("insert into user_roles (user_id, role_id) select ?, id from roles where code = 'ADMIN'", u.id());
        admin = login(u.email(), PASSWORD);
        course = insert("courses", Map.of("slug", "steps-" + UUID.randomUUID(), "title", "Khóa", "status", "PUBLISHED", "target_type", "IELTS"));
        level = insert("course_levels", Map.of("course_id", course, "code", "A", "title", "Level A", "status", "PUBLISHED"));
        topic = newTopic(false, 0);
    }

    private long newTopic(boolean free, int order) {
        return insert("topics", Map.of("level_id", level, "title", "Unit", "is_free_trial", free, "status", "PUBLISHED", "sort_order", order));
    }

    // ---- dữ liệu mẫu ----

    private static Map<String, Object> options(String id, String text) {
        return Map.of("id", id, "text", text);
    }

    private static Map<String, Object> question(String id, String kind, Object answer, Object... options) {
        var q = new HashMap<String, Object>(Map.of("id", id, "kind", kind, "prompt", "Câu " + id, "hint", "gợi ý " + id,
                "explanation", "giải thích " + id));
        q.put("answer", answer);
        q.put("options", List.of(options));
        return q;
    }

    private static Map<String, Object> practice() {
        return Map.of("type", "QUICK_PRACTICE", "content", Map.of("title", "Luyện", "questions", List.of(
                question("c", "CHOICE_ONE", "bbb", options("aaa", "sai"), options("bbb", "đúng")),
                question("f", "FILL_BLANK", List.of("goes")),
                question("o", "ORDERING", List.of("x", "y", "z"), options("x", "I"), options("y", "am"), options("z", "here")))));
    }

    private static Map<String, Object> recap() {
        return Map.of("type", "RECAP", "content", Map.of("cards", List.of("Ghi nhớ")));
    }

    private long stepsLesson(long topicId, int order) throws Exception {
        var created = read(send(body(MockMvcRequestBuilders.post(CMS + "/topics/" + topicId + "/lessons"), Map.of("type", "GRAMMAR",
                "title", "Bài bước", "presentation", "STEPS", "estimatedMinutes", 10, "learningObjective", "Hiểu thì", "sortOrder", order)),
                admin.accessToken()).andExpect(status().is2xxSuccessful()));
        return created.get("id").asLong();
    }

    private static org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder body(
            org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder req, Object body) throws Exception {
        return req.contentType(MediaType.APPLICATION_JSON).content(new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(body));
    }

    private ResultActions saveSteps(long lesson, long version, List<Map<String, Object>> steps) throws Exception {
        return send(body(MockMvcRequestBuilders.put(CMS + "/lessons/" + lesson + "/steps"), Map.of("version", version, "steps", steps)),
                admin.accessToken());
    }

    private ResultActions publish(long lesson) throws Exception {
        return send(MockMvcRequestBuilders.post(CMS + "/lessons/" + lesson + "/publish"), admin.accessToken());
    }

    private JsonNode read(ResultActions r) throws Exception {
        return json.readTree(r.andReturn().getResponse().getContentAsString());
    }

    private Account learner() throws Exception {
        var s = student(0);
        jdbc.update("insert into user_course_enrollments (user_id, course_id, status, starts_at, expires_at) values (?, ?, 'ACTIVE', ?, null)",
                s.id(), course, OffsetDateTime.parse("2020-01-01T00:00:00Z"));
        return s;
    }

    private long published(long topicId, int order) throws Exception {
        long lesson = stepsLesson(topicId, order);
        saveSteps(lesson, 0, List.of(practice(), recap())).andExpect(status().isOk());
        publish(lesson).andExpect(status().isOk());
        return lesson;
    }

    private JsonNode steps(long lesson, Account u) throws Exception {
        return read(getJson("/api/lessons/" + lesson + "/steps", u).andExpect(status().isOk()));
    }

    private ResultActions check(long lesson, long step, Account u, String question, Object answer) throws Exception {
        return postJson("/api/lessons/" + lesson + "/steps/" + step + "/check", u, Map.of("questionId", question, "answer", answer));
    }

    private ResultActions pass(long lesson, long step, Account u) throws Exception {
        return postJson("/api/lessons/" + lesson + "/steps/" + step + "/pass", u, Map.of());
    }

    private ResultActions complete(long lesson, Account u) throws Exception {
        return postJson("/api/lessons/" + lesson + "/steps/complete", u, Map.of());
    }

    // ---- CMS ----

    @Test
    void publishIsBlockedUntilEveryStepIsCompleteAndVideoIsNotNeeded() throws Exception {
        long lesson = stepsLesson(topic, 0);
        publish(lesson).andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.detailCodes.steps").value("lesson_steps_incomplete"));
        var draft = read(saveSteps(lesson, 0, List.of(recap(), Map.of("type", "RECAP", "content", Map.of()))).andExpect(status().isOk()));
        assertTrue(draft.at("/steps/0/complete").asBoolean());
        assertFalse(draft.at("/steps/1/complete").asBoolean());
        publish(lesson).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.details.invalidStepIds[0]").value(draft.at("/steps/1/id").asLong()));
        saveSteps(lesson, 1, List.of(practice())).andExpect(status().isOk());
        publish(lesson).andExpect(status().isOk());

        // bài đang xuất bản: không nhận bản làm thiếu nội dung, không đổi cách trình bày
        saveSteps(lesson, 2, List.of()).andExpect(status().isBadRequest());
        assertEquals(1, steps(lesson, learner()).get("steps").size());
        send(body(MockMvcRequestBuilders.patch(CMS + "/lessons/" + lesson), Map.of("presentation", "VIDEO")), admin.accessToken())
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.detailCodes.presentation").value("lesson_presentation_draft_only"));
    }

    @Test
    void staleVersionGets409AndOrderAndDuplicateAreSaved() throws Exception {
        long lesson = stepsLesson(topic, 0);
        var first = read(saveSteps(lesson, 0, List.of(practice(), recap())).andExpect(status().isOk()));
        saveSteps(lesson, 0, List.of(recap())).andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("lesson_steps_conflict"));

        var moved = new HashMap<>(recap());
        moved.put("id", first.at("/steps/1/id").asLong());
        var kept = new HashMap<>(practice());
        kept.put("id", first.at("/steps/0/id").asLong());
        var second = read(saveSteps(lesson, 1, List.of(moved, kept, recap())).andExpect(status().isOk()));
        assertEquals(List.of("RECAP", "QUICK_PRACTICE", "RECAP"), second.get("steps").findValuesAsText("type"));
        assertEquals(first.at("/steps/0/id").asLong(), second.at("/steps/1/id").asLong());
        saveSteps(lesson, 2, List.of()).andExpect(status().isOk()).andExpect(jsonPath("$.steps").isEmpty());
    }

    @Test
    void audioMustBeReadyAndIsReferenced() throws Exception {
        long lesson = stepsLesson(topic, 0);
        long audio = insert("media_assets", Map.of("kind", "AUDIO", "status", "READY", "storage_key", "media/" + UUID.randomUUID(),
                "mime", "audio/mpeg", "size_bytes", 10L, "duration_ms", 40, "uploaded_by", admin.id()));
        Map<String, Object> reading = Map.of("type", "BILINGUAL_READING", "content",
                Map.of("lines", List.of(Map.of("text", "Hi", "translation", "Chào", "audioId", audio))));
        saveSteps(lesson, 0, List.of(reading)).andExpect(status().isOk()).andExpect(jsonPath("$.audioUrls." + audio).isString());
        assertEquals(1, jdbc.queryForObject("select count(*) from lesson_step_media where media_id = ?", Integer.class, audio));
        saveSteps(lesson, 1, List.of(Map.of("type", "BILINGUAL_READING", "content",
                Map.of("lines", List.of(Map.of("text", "Hi", "translation", "Chào", "audioId", 999999999L))))))
                .andExpect(status().isBadRequest());
        org.junit.jupiter.api.Assertions.assertThrows(Exception.class, () -> jdbc.update("delete from media_assets where id = ?", audio));
    }

    // ---- học viên ----

    @Test
    void answersStayHiddenUntilTheSecondMistake() throws Exception {
        long lesson = published(topic, 0);
        var u = learner();
        var view = steps(lesson, u);
        String raw = view.toString();
        assertFalse(raw.contains("giải thích"), raw);
        assertFalse(raw.contains("gợi ý"), raw);
        assertFalse(raw.contains("goes"), raw);
        assertFalse(raw.contains("\"answer\""), raw);
        long step = view.at("/steps/0/id").asLong();

        check(lesson, step, u, "c", "aaa").andExpect(status().isOk()).andExpect(jsonPath("$.correct").value(false))
                .andExpect(jsonPath("$.hint").value("gợi ý c")).andExpect(jsonPath("$.solution").doesNotExist())
                .andExpect(jsonPath("$.explanation").doesNotExist());
        check(lesson, step, u, "c", "aaa").andExpect(jsonPath("$.tries").value(2)).andExpect(jsonPath("$.solution").value("bbb"))
                .andExpect(jsonPath("$.explanation").value("giải thích c"));
        check(lesson, step, u, "f", " Goes. ").andExpect(jsonPath("$.correct").value(true));
        check(lesson, step, u, "o", List.of("x", "y", "z")).andExpect(jsonPath("$.correct").value(true));
        check(lesson, step, u, "o", List.of("x")).andExpect(status().isBadRequest());
        check(lesson, step, u, "nope", "a").andExpect(status().isNotFound());

        // tải lại: phần đã làm còn nguyên
        var again = steps(lesson, u);
        assertEquals(2, again.at("/steps/0/state/questions/c/tries").asInt());
        assertEquals("bbb", again.at("/steps/0/state/questions/c/solution").asText());
    }

    @Test
    void completionNeedsEveryStepPassedAndUnlocksTheNextUnit() throws Exception {
        long lesson = published(topic, 0);
        long nextTopic = newTopic(false, 1);
        long next = published(nextTopic, 0);
        send(body(MockMvcRequestBuilders.patch(CMS + "/courses/" + course), Map.of("sequential", true)), admin.accessToken())
                .andExpect(status().isOk());
        var u = learner();
        getJson("/api/lessons/" + next + "/steps", u).andExpect(status().isForbidden()).andExpect(jsonPath("$.error.code").value("unit_locked"));
        var view = steps(lesson, u);
        long first = view.at("/steps/0/id").asLong();
        pass(lesson, first, u).andExpect(status().isNoContent());
        complete(lesson, u).andExpect(status().isConflict()).andExpect(jsonPath("$.error.details.remainingStepIds[0]")
                .value(view.at("/steps/1/id").asLong()));
        postJson("/api/lessons/" + lesson + "/progress", u, Map.of("positionSec", 1, "watchedDeltaSec", 1)).andExpect(status().isBadRequest());
        pass(lesson, view.at("/steps/1/id").asLong(), u).andExpect(status().isNoContent());
        complete(lesson, u).andExpect(status().isOk()).andExpect(jsonPath("$.completed").value(true));
        complete(lesson, u).andExpect(status().isOk());
        steps(next, u);
        var after = steps(lesson, u);
        assertTrue(after.get("completed").asBoolean());
        assertTrue(after.at("/steps/0/state/questions/c/skipped").asBoolean());
    }

    @Test
    void editedStepLosesItsStateAndOthersKeepIt() throws Exception {
        long lesson = published(topic, 0);
        var u = learner();
        var view = steps(lesson, u);
        long first = view.at("/steps/0/id").asLong();
        long second = view.at("/steps/1/id").asLong();
        pass(lesson, first, u).andExpect(status().isNoContent());
        pass(lesson, second, u).andExpect(status().isNoContent());
        var kept = new HashMap<>(practice());
        kept.put("id", first);
        var edited = new ArrayList<Map<String, Object>>(List.of(kept));
        edited.add(Map.of("id", second, "type", "RECAP", "content", Map.of("cards", List.of("Mới"))));
        saveSteps(lesson, 1, edited).andExpect(status().isOk());
        var now = steps(lesson, u);
        assertTrue(now.at("/steps/0/state/passed").asBoolean());
        assertFalse(now.at("/steps/1/state/passed").asBoolean());
    }

    @Test
    void strangersAndGuestsFollowTheVideoLessonRules() throws Exception {
        long locked = published(topic, 0);
        long trial = published(newTopic(true, 1), 0);
        getJson("/api/lessons/" + locked + "/steps", student(0)).andExpect(status().isForbidden());
        mvc.perform(MockMvcRequestBuilders.get("/api/lessons/" + locked + "/steps")).andExpect(status().isForbidden());
        var view = read(mvc.perform(MockMvcRequestBuilders.get("/api/lessons/" + trial + "/steps")).andExpect(status().isOk()));
        long step = view.at("/steps/0/id").asLong();
        String url = "/api/lessons/" + trial + "/steps/" + step;
        mvc.perform(body(MockMvcRequestBuilders.post(url + "/check"), Map.of("questionId", "c", "answer", "aaa", "attempt", 2)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.solution").value("bbb"));
        mvc.perform(body(MockMvcRequestBuilders.post(url + "/pass"), Map.of())).andExpect(status().isUnauthorized());
        assertEquals(0, jdbc.queryForObject("select count(*) from lesson_step_progress where lesson_id = ?", Integer.class, trial));
    }

    @Test
    void duplicateSectionCopiesStepsAndDeleteRemovesThem() throws Exception {
        long lesson = published(topic, 0);
        var layout = Map.of("version", 0, "sections", List.of(Map.of("title", "Phần", "items",
                List.of(Map.of("kind", "LESSON", "id", lesson)))), "unsectioned", List.of());
        var saved = read(send(body(MockMvcRequestBuilders.put(CMS + "/topics/" + topic + "/layout"), layout), admin.accessToken())
                .andExpect(status().isOk()));
        long section = jdbc.queryForObject("select section_id from lessons where id = ?", Long.class, lesson);
        send(body(MockMvcRequestBuilders.post(CMS + "/topics/" + topic + "/sections/" + section + "/duplicate"),
                Map.of("version", saved.get("version").asInt())), admin.accessToken()).andExpect(status().isCreated());
        long copy = jdbc.queryForObject("select id from lessons where topic_id = ? and id <> ?", Long.class, topic, lesson);
        assertEquals("STEPS", jdbc.queryForObject("select presentation from lessons where id = ?", String.class, copy));
        assertEquals(2, jdbc.queryForObject("select count(*) from lesson_steps where lesson_id = ?", Integer.class, copy));
        send(MockMvcRequestBuilders.delete(CMS + "/lessons/" + copy), admin.accessToken()).andExpect(status().is2xxSuccessful());
        assertEquals(0, jdbc.queryForObject("select count(*) from lesson_steps where lesson_id = ?", Integer.class, copy));
    }
}
