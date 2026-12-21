package com.pps.smartenglish.pronunciation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pps.smartenglish.pronunciation.config.PronunciationProperties;
import com.pps.smartenglish.support.ApiTestBase;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.SimpleJdbcInsert;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/**
 * Tester đợt FR-AI-05 (PR 199): quyền theo bản ghi ở các nhánh PronunciationApiTest chưa phủ (mục bị xóa, enrollment hết hạn,
 * cấp cha chưa phát hành, mất learn.access), body/path bất thường, XP không cộng khi lỗi, rate limit theo từng học viên,
 * JSON học viên không lộ thêm trường và nhân bản phần chép đúng chuỗi âm.
 */
class PronunciationTesterTest extends ApiTestBase {

    private static final String PASSWORD = "Password123!";
    private static final String API = "/api/me/pronunciation";
    private static final String CMS = "/api/admin/cms";

    @Autowired PronunciationProperties props;

    // ---- dữ liệu mẫu (cùng cách PronunciationApiTest) ----

    private long insert(String table, Map<String, Object> cols) {
        return new SimpleJdbcInsert(jdbc).withTableName(table).usingGeneratedKeyColumns("id")
                .usingColumns(cols.keySet().toArray(String[]::new)).executeAndReturnKey(cols).longValue();
    }

    private long course(String status) {
        return insert("courses", Map.of("slug", "prt-" + UUID.randomUUID(), "title", "Khóa", "status", status));
    }

    private long level(long course, String status) {
        return insert("course_levels", Map.of("course_id", course, "code", "A", "title", "Level A", "status", status));
    }

    private long topic(long level, boolean free, String status) {
        return insert("topics", Map.of("level_id", level, "title", "Topic", "is_free_trial", free, "status", status));
    }

    private long lesson(long topic, String status) {
        return insert("lessons", Map.of("topic_id", topic, "type", "VOCABULARY", "title", "Bài", "status", status));
    }

    private long openLesson() {
        return lesson(topic(level(course("PUBLISHED"), "PUBLISHED"), true, "PUBLISHED"), "PUBLISHED");
    }

    private long glossary(long lesson, String phrase, String phones) {
        var cols = new HashMap<String, Object>(Map.of("lesson_id", lesson, "phrase", phrase, "phrase_key", phrase.toLowerCase(),
                "meaning_vi", "nghĩa", "source", "MANUAL"));
        cols.put("phones", phones);
        return insert("lesson_glossary", cols);
    }

    private Account withRole(String role) throws Exception {
        var u = register(newEmail(), PASSWORD);
        jdbc.update("delete from user_roles where user_id = ?", u.id());
        jdbc.update("insert into user_roles (user_id, role_id) select ?, id from roles where code = ?", u.id(), role);
        return login(u.email(), PASSWORD);
    }

    private ResultActions word(Account u, Object glossaryId) throws Exception {
        return send(get(API + "/words/" + glossaryId), u.accessToken());
    }

    private ResultActions attempt(Account u, Object glossaryId, Object score) throws Exception {
        var body = new HashMap<String, Object>();
        body.put("glossaryId", glossaryId);
        body.put("score", score);
        return raw(u, json.writeValueAsString(body));
    }

    private ResultActions raw(Account u, String body) throws Exception {
        return send(MockMvcRequestBuilders.post(API + "/attempts").contentType(MediaType.APPLICATION_JSON).content(body), u.accessToken());
    }

    private long xp(Account u) {
        return jdbc.queryForObject("select xp from user_profiles where user_id = ?", Long.class, u.id());
    }

    private int attempts(Account u) {
        return count("select count(*) from word_pronunciation_attempts where user_id = ?", u.id());
    }

    private int xpEvents(Account u) {
        return count("select count(*) from xp_events where user_id = ? and source = 'PRONUNCIATION'", u.id());
    }

    /** Không có lượt, tiến độ hay XP nào được ghi cho học viên. */
    private void nothingWritten(Account u, long xpBefore) {
        assertEquals(0, attempts(u));
        assertEquals(0, count("select count(*) from word_pronunciation_progress where user_id = ?", u.id()));
        assertEquals(0, xpEvents(u));
        assertEquals(xpBefore, xp(u));
    }

    // ---- quyền theo bản ghi ----

    @Test
    void practicedGlossaryEntryCannotBeDeletedSoLearnerHistoryStays() throws Exception {
        long ls = openLesson();
        long g = glossary(ls, "hello", "HH AH L OW");
        var u = register(newEmail(), PASSWORD);
        attempt(u, g, 60).andExpect(status().isOk());
        long xpAfterAttempt = xp(u);

        send(delete(CMS + "/glossary/" + g), withRole("EDITOR").accessToken()).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("glossary_in_use"));

        assertEquals(1, count("select count(*) from lesson_glossary where id = ?", g));
        assertEquals(1, count("select count(*) from word_pronunciation_attempts where glossary_id = ?", g));
        word(u, g).andExpect(status().isOk()).andExpect(jsonPath("$.bestScore").value(60));
        assertEquals(1, xpEvents(u));
        assertEquals(xpAfterAttempt, xp(u));
    }

    @Test
    void unpracticedGlossaryEntryDeletedByCmsIsNotFound() throws Exception {
        long ls = openLesson();
        long g = glossary(ls, "hello", "HH AH L OW");
        var u = register(newEmail(), PASSWORD);
        long before = xp(u);

        send(delete(CMS + "/glossary/" + g), withRole("EDITOR").accessToken()).andExpect(status().isNoContent());

        word(u, g).andExpect(status().isNotFound()).andExpect(jsonPath("$.error.code").value("glossary_not_found"));
        attempt(u, g, 90).andExpect(status().isNotFound()).andExpect(jsonPath("$.error.code").value("glossary_not_found"));
        nothingWritten(u, before);
    }

    @Test
    void expiredEnrollmentNoLongerOpensThePaidLesson() throws Exception {
        long c = course("PUBLISHED");
        long g = glossary(lesson(topic(level(c, "PUBLISHED"), false, "PUBLISHED"), "PUBLISHED"), "hello", "HH AH L OW");
        var u = register(newEmail(), PASSWORD);
        jdbc.update("insert into user_course_enrollments (user_id, course_id, status, starts_at, expires_at) "
                + "values (?, ?, 'ACTIVE', TIMESTAMP '2020-01-01 00:00:00', TIMESTAMP '2021-01-01 00:00:00')", u.id(), c);
        long before = xp(u);

        word(u, g).andExpect(status().isForbidden()).andExpect(jsonPath("$.error.code").value("lesson_locked"));
        attempt(u, g, 80).andExpect(status().isForbidden()).andExpect(jsonPath("$.error.code").value("lesson_locked"));
        nothingWritten(u, before);
    }

    @Test
    void unpublishedParentHidesTheLessonLikeTheLessonPlayer() throws Exception {
        var u = register(newEmail(), PASSWORD);
        long before = xp(u);
        long draftCourse = glossary(lesson(topic(level(course("DRAFT"), "PUBLISHED"), true, "PUBLISHED"), "PUBLISHED"), "hello", "HH AH L OW");
        long draftLevel = glossary(lesson(topic(level(course("PUBLISHED"), "DRAFT"), true, "PUBLISHED"), "PUBLISHED"), "hello", "HH AH L OW");
        long draftTopic = glossary(lesson(topic(level(course("PUBLISHED"), "PUBLISHED"), true, "DRAFT"), "PUBLISHED"), "hello", "HH AH L OW");
        for (long g : new long[] {draftCourse, draftLevel, draftTopic}) {
            word(u, g).andExpect(status().isNotFound()).andExpect(jsonPath("$.error.code").value("lesson_not_found"));
            attempt(u, g, 70).andExpect(status().isNotFound()).andExpect(jsonPath("$.error.code").value("lesson_not_found"));
        }
        nothingWritten(u, before);
    }

    /** BFLA: khu Học viên (D-186), người không có learn.access không đọc/ghi được kể cả bài học thử. */
    @Test
    void accountWithoutLearnAccessIsRejected() throws Exception {
        long g = glossary(openLesson(), "hello", "HH AH L OW");
        var teacher = withRole("TEACHER");
        word(teacher, g).andExpect(status().isForbidden()).andExpect(jsonPath("$.error.code").value("forbidden"));
        attempt(teacher, g, 70).andExpect(status().isForbidden()).andExpect(jsonPath("$.error.code").value("forbidden"));
        assertEquals(0, attempts(teacher));
        assertEquals(0, xpEvents(teacher));
    }

    // ---- body và path bất thường: 400/404, không 500, không ghi ----

    @Test
    void oddBodiesAndPathsAreRejectedWithoutWrites() throws Exception {
        long g = glossary(openLesson(), "hello", "HH AH L OW");
        var u = register(newEmail(), PASSWORD);
        long before = xp(u);

        for (Object id : new Object[] {"-1", "0", "99999999999999999999", "1.5"}) {
            word(u, id).andExpect(status().isNotFound()).andExpect(jsonPath("$.error.code").value("glossary_not_found"));
        }
        attempt(u, -1L, 50).andExpect(status().isNotFound());
        attempt(u, 0L, 50).andExpect(status().isNotFound());
        attempt(u, Long.MAX_VALUE, 50).andExpect(status().isNotFound());

        for (String body : List.of(
                "{\"glossaryId\":99999999999999999999,\"score\":50}", // vượt long
                "{\"glossaryId\":" + g + ",\"score\":99999999999}", // vượt int
                "{\"glossaryId\":" + g + ",\"score\":\"abc\"}",
                "{\"glossaryId\":" + g + ",\"score\":{}}",
                "{\"glossaryId\":\"x\",\"score\":50}",
                "{\"glossaryId\":" + g + ",\"score\":50",
                "[]",
                "")) {
            int s = raw(u, body).andReturn().getResponse().getStatus();
            assertEquals(400, s, "body " + body);
        }
        attempt(u, g, Integer.MIN_VALUE).andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.code").value("validation_failed"));
        attempt(u, g, Integer.MAX_VALUE).andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.code").value("validation_failed"));
        nothingWritten(u, before);

        // biên hợp lệ 0 và 100
        attempt(u, g, 0).andExpect(status().isOk()).andExpect(jsonPath("$.bestScore").value(0));
        attempt(u, g, 100).andExpect(status().isOk()).andExpect(jsonPath("$.bestScore").value(100));
    }

    /** API3 mass assignment: trường thừa (userId, xp, bestScore, attempts) bị bỏ qua, lượt ghi cho chính người gọi. */
    @Test
    void extraFieldsInTheBodyAreIgnored() throws Exception {
        long g = glossary(openLesson(), "hello", "HH AH L OW");
        var victim = register(newEmail(), PASSWORD);
        var u = register(newEmail(), PASSWORD);
        long before = xp(u);
        raw(u, "{\"glossaryId\":" + g + ",\"score\":40,\"userId\":" + victim.id() + ",\"xp\":500,\"bestScore\":100,\"attempts\":99}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.bestScore").value(40)).andExpect(jsonPath("$.attempts").value(1))
                .andExpect(jsonPath("$.xp").value(props.xpPerAttempt()));
        assertEquals(1, attempts(u));
        assertEquals(0, attempts(victim));
        assertEquals(before + props.xpPerAttempt(), xp(u));
    }

    // ---- XP ----

    @Test
    void eachXpEventPointsAtItsOwnAttemptAndErrorsGrantNothing() throws Exception {
        long ls = openLesson();
        long g = glossary(ls, "hello", "HH AH L OW");
        long noPhones = glossary(ls, "zzyzxq", null);
        var u = register(newEmail(), PASSWORD);
        long before = xp(u);

        attempt(u, noPhones, 50).andExpect(status().isConflict());
        attempt(u, g, 101).andExpect(status().isBadRequest());
        assertEquals(0, xpEvents(u));
        assertEquals(before, xp(u));

        attempt(u, g, 10).andExpect(status().isOk());
        attempt(u, g, 10).andExpect(status().isOk());
        List<Long> attemptIds = jdbc.queryForList("select id from word_pronunciation_attempts where user_id = ? order by id", Long.class, u.id());
        List<Long> refs = jdbc.queryForList("select ref_id from xp_events where user_id = ? and source = 'PRONUNCIATION' order by ref_id",
                Long.class, u.id());
        assertEquals(attemptIds, refs);
        assertEquals(before + 2L * props.xpPerAttempt(), xp(u));
    }

    /** Giới hạn theo từng học viên: người này bị 429 không chặn người khác; lượt 429 không ghi gì, không cộng XP. */
    @Test
    void rateLimitIsPerLearnerAndRejectedAttemptsGrantNoXp() throws Exception {
        long g = glossary(openLesson(), "hello", "HH AH L OW");
        var spammer = register(newEmail(), PASSWORD);
        var other = register(newEmail(), PASSWORD);
        for (int i = 0; i < props.attemptsPerMinute(); i++) {
            attempt(spammer, g, 50).andExpect(status().isOk());
        }
        long xpAtLimit = xp(spammer);
        for (int i = 0; i < 3; i++) {
            attempt(spammer, g, 100).andExpect(status().isTooManyRequests());
        }
        assertEquals(xpAtLimit, xp(spammer));
        assertEquals(props.attemptsPerMinute(), xpEvents(spammer));
        word(spammer, g).andExpect(status().isOk()).andExpect(jsonPath("$.bestScore").value(50)); // đọc không bị giới hạn
        attempt(other, g, 70).andExpect(status().isOk()).andExpect(jsonPath("$.attempts").value(1));
    }

    // ---- JSON học viên ----

    /** Glossary trong JSON bài học chỉ có đúng các trường đã thiết kế (không lộ lessonId, phraseKey, createdAt...). */
    @Test
    void learnerLessonGlossaryExposesOnlyTheDesignedFields() throws Exception {
        long ls = openLesson();
        glossary(ls, "hello", "HH AH L OW");
        var u = register(newEmail(), PASSWORD);
        var body = json.readTree(send(get("/api/lessons/" + ls), u.accessToken()).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        var item = body.get("glossary").get(0);
        Set<String> fields = new HashSet<>();
        item.fieldNames().forEachRemaining(fields::add);
        Set<String> allowed = Set.of("id", "phrase", "partOfSpeech", "meaningVi", "example", "source", "phones",
                "stressedPhones"); // D-241: bản có dấu nhấn để web dựng IPA
        assertTrue(allowed.containsAll(fields), "trường thừa: " + fields);
        assertTrue(fields.containsAll(Set.of("id", "phrase", "phones")), "thiếu trường: " + fields);
        assertEquals("HH AH L OW", item.get("phones").asText());
    }

    // ---- nhân bản phần (SectionContentCopier) ----

    @Test
    void duplicatingASectionCopiesTheGlossaryPhones() throws Exception {
        var admin = withRole("ADMIN");
        long t = topic(level(course("PUBLISHED"), "PUBLISHED"), true, "PUBLISHED");
        long ls = lesson(t, "PUBLISHED");
        glossary(ls, "hello", "HH EH L OW"); // chuỗi Phòng Đào tạo đã sửa tay, khác CMUdict
        glossary(ls, "zzyzxq", null);
        var section = new HashMap<String, Object>();
        section.put("title", "Nguồn");
        section.put("items", List.of(Map.of("kind", "LESSON", "id", ls)));
        send(MockMvcRequestBuilders.put(CMS + "/topics/" + t + "/layout").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("version", 0, "sections", List.of(section), "unsectioned", List.of()))),
                admin.accessToken()).andExpect(status().isOk());
        long sectionId = jdbc.queryForObject("select id from topic_sections where topic_id = ? and title = 'Nguồn'", Long.class, t);

        send(MockMvcRequestBuilders.post(CMS + "/topics/" + t + "/sections/" + sectionId + "/duplicate")
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("version", 1))), admin.accessToken())
                .andExpect(status().isCreated());

        long copy = jdbc.queryForObject("select id from lessons where topic_id = ? and id <> ?", Long.class, t, ls);
        assertEquals("HH EH L OW", jdbc.queryForObject("select phones from lesson_glossary where lesson_id = ? and phrase = 'hello'",
                String.class, copy));
        assertEquals(1, count("select count(*) from lesson_glossary where lesson_id = ? and phrase = 'zzyzxq' and phones is null", copy));
    }
}
