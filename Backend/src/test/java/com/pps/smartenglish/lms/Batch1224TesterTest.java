package com.pps.smartenglish.lms;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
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
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** Đợt 24/12: chỗ giao nhau giữa bước bài học, thẻ từ, mở unit và quyền soạn (FR-LMS-04, 05, 07, D-231, D-259). */
class Batch1224TesterTest extends AiTestSupport {

    private static final String CMS = "/api/admin/cms";
    private static final String WITH_NUL = "a" + (char) 0 + "b";

    private Account admin;
    private long course;
    private long level;
    private long first;
    private long second;
    private long lesson1;
    private long lesson2;

    @BeforeEach
    void setUp() throws Exception {
        admin = staff("ADMIN");
        course = insert("courses", Map.of("slug", "b24-" + UUID.randomUUID(), "title", "Khóa", "status", "PUBLISHED",
                "target_type", "IELTS", "sequential", true));
        level = insert("course_levels", Map.of("course_id", course, "code", "A", "title", "Level A", "status", "PUBLISHED"));
        first = topic(0);
        second = topic(1);
        lesson1 = video(first);
        lesson2 = video(second);
    }

    // ---- D-259 ----

    /** Học viên đã học unit 2 từ trước bản này: chưa có dòng unit_openings nào. */
    @Test
    void unitAlreadyStudiedBeforeUpgradeStaysOpenWhenEarlierUnitGainsCards() throws Exception {
        var s = learner();
        done(s, lesson1);
        done(s, lesson2);
        backfill(); // dữ liệu có trước bản nâng cấp được V101 nạp
        publishedSet(first);
        assertEquals(200, call("GET", "/api/lessons/" + lesson2, s, null).getStatus(), "D-259: unit 2 đã học dở phải giữ mở");
    }

    /** Xong mục cuối (bài video, bộ bài tập) thì ghi mở unit ngay, chưa cần tải lộ trình. */
    @Test
    void finishingLessonAndExerciseRecordsTheNextUnit() throws Exception {
        long bank = insert("question_banks", Map.of("topic_id", first, "title", "Bộ", "is_trial", false, "status", "PUBLISHED"));
        writingQuestion(bank);
        long third = topic(2);
        video(third);
        var s = learner();
        String opened = "select count(*) from unit_openings where user_id = ? and topic_id = ?";
        watch(s, lesson1);
        assertEquals(0, count(opened, s.id(), second));
        long attempt = body(call("POST", "/api/banks/" + bank + "/attempts", s, Map.of())).get("id").asLong();
        assertEquals(200, call("POST", "/api/attempts/" + attempt + "/submit", s, Map.of("answers", List.of())).getStatus());
        awaitUnitOpenings();
        assertEquals(1, count(opened, s.id(), second)); // nộp bộ bài tập
        assertEquals(0, count(opened, s.id(), third));
        watch(s, lesson2);
        awaitUnitOpenings();
        assertEquals(1, count(opened, s.id(), third)); // xong bài video
    }

    /** Máy chủ chặn trần giây mỗi lần báo nên báo hai lần mới đủ. */
    private void watch(Account s, long lesson) throws Exception {
        for (int i = 0; i < 3; i++) {
            assertEquals(200, call("POST", "/api/lessons/" + lesson + "/progress", s, Map.of("positionSec", 60, "watchedDeltaSec", 20)).getStatus());
        }
    }

    private void backfill() throws Exception {
        var sql = java.nio.file.Files.readString(java.nio.file.Path.of("src/main/resources/db/migration/V101__unit_openings.sql"));
        jdbc.execute(sql.substring(sql.indexOf("INSERT INTO unit_openings")));
    }

    /** Vừa xong unit 1 trên bản mới nhưng chưa tải lại lộ trình thì người soạn thêm thẻ từ vào unit 1. */
    @Test
    void unitOpenedByFinishingCardsStaysOpenWithoutReloadingTheRoadmap() throws Exception {
        long set = publishedSet(first);
        var s = learner();
        done(s, lesson1);
        long card = jdbc.queryForObject("select id from flashcards where set_id = ?", Long.class, set);
        assertEquals(200, call("PUT", "/api/me/flashcard-sets/" + set + "/cards/" + card, s, Map.of("flipped", true)).getStatus());
        awaitUnitOpenings();
        publishedSet(first);
        assertEquals(200, call("GET", "/api/lessons/" + lesson2, s, null).getStatus());
    }

    /** Điều kiện mở unit gồm đủ bài video, bài theo bước, thẻ từ và bộ bài tập. */
    @Test
    void gateNeedsVideoStepsCardsAndBankTogether() throws Exception {
        long set = publishedSet(first);
        long steps = publishedSteps(first, List.of(fill()));
        long bank = insert("question_banks", Map.of("topic_id", first, "title", "Bộ", "is_trial", false, "status", "PUBLISHED"));
        writingQuestion(bank); // bộ rỗng không tính
        var s = learner();
        String next = "/api/lessons/" + lesson2;
        assertEquals(403, call("GET", next, s, null).getStatus());
        done(s, lesson1);
        assertEquals(403, call("GET", next, s, null).getStatus());
        long step = body(call("GET", "/api/lessons/" + steps + "/steps", s, null)).at("/steps/0/id").asLong();
        assertEquals(204, call("POST", "/api/lessons/" + steps + "/steps/" + step + "/pass", s, Map.of()).getStatus());
        assertEquals(200, call("POST", "/api/lessons/" + steps + "/steps/complete", s, Map.of()).getStatus());
        assertEquals(403, call("GET", next, s, null).getStatus());
        long card = jdbc.queryForObject("select id from flashcards where set_id = ?", Long.class, set);
        call("PUT", "/api/me/flashcard-sets/" + set + "/cards/" + card, s, Map.of("flipped", true));
        assertEquals(403, call("GET", next, s, null).getStatus());
        jdbc.update("insert into student_exercise_attempts (user_id, bank_id, submitted_at, score, max_score) values (?, ?, now(), 0, 1)", s.id(), bank);
        assertEquals(200, call("GET", next, s, null).getStatus());
    }

    // ---- quyền ----

    @Test
    void newAuthoringApisRejectLearnersAndAssistants() throws Exception {
        long set = publishedSet(first);
        long steps = publishedSteps(first, List.of(fill()));
        for (var who : List.of(learner(), staff("ASSISTANT"))) {
            for (var c : List.of(List.of("GET", "/lessons/" + steps + "/steps"), List.of("PUT", "/lessons/" + steps + "/steps"),
                    List.of("GET", "/flashcard-sets/" + set), List.of("PATCH", "/flashcard-sets/" + set), List.of("DELETE", "/flashcard-sets/" + set),
                    List.of("POST", "/flashcard-sets/" + set + "/cards"), List.of("PUT", "/flashcard-sets/" + set + "/order"),
                    List.of("POST", "/flashcard-sets/" + set + "/glossary"), List.of("POST", "/topics/" + first + "/flashcard-sets"),
                    List.of("POST", "/flashcard-sets/" + set + "/unpublish"))) {
                var r = call(c.get(0), CMS + c.get(1), who, "GET".equals(c.get(0)) ? null : Map.of());
                assertEquals(403, r.getStatus(), c + r.getContentAsString());
            }
        }
        assertEquals(401, mvc.perform(MockMvcRequestBuilders.get("/api/me/flashcard-sets/" + set)).andReturn().getResponse().getStatus());
    }

    /** id bước của bài khác, bước của bài nháp hay bài chưa mua không dùng được qua bài mình có quyền. */
    @Test
    void stepIdsCannotCrossLessons() throws Exception {
        long mine = publishedSteps(first, List.of(fill()));
        long locked = publishedSteps(second, List.of(fill()));
        long foreign = jdbc.queryForObject("select id from lesson_steps where lesson_id = ?", Long.class, locked);
        var s = learner();
        for (String action : List.of("check", "pass")) {
            var r = call("POST", "/api/lessons/" + mine + "/steps/" + foreign + "/" + action, s, Map.of("questionId", "f", "answer", "x"));
            assertEquals(404, r.getStatus(), r.getContentAsString());
            r = call("POST", "/api/lessons/" + locked + "/steps/" + foreign + "/" + action, s, Map.of("questionId", "f", "answer", "x"));
            assertEquals(403, r.getStatus(), r.getContentAsString());
        }
        call("POST", CMS + "/lessons/" + mine + "/unpublish", admin, null);
        int status = call("GET", "/api/lessons/" + mine + "/steps", s, null).getStatus();
        assertTrue(status == 403 || status == 404, "bài nháp lộ cho học viên: " + status);
    }

    // ---- đầu vào xấu ----

    @Test
    void nulCharacterIsRejectedNotServerError() throws Exception {
        long steps = publishedSteps(first, List.of(fill()));
        long step = jdbc.queryForObject("select id from lesson_steps where lesson_id = ?", Long.class, steps);
        long set = publishedSet(first);
        var s = learner();
        var out = new HashMap<String, Integer>();
        out.put("check", call("POST", "/api/lessons/" + steps + "/steps/" + step + "/check", s, Map.of("questionId", "f", "answer", WITH_NUL)).getStatus());
        out.put("steps", call("PUT", CMS + "/lessons/" + steps + "/steps", admin, Map.of("version", 1, "steps",
                List.of(Map.of("type", "RECAP", "content", Map.of("cards", List.of(WITH_NUL)))))).getStatus());
        out.put("card", call("POST", CMS + "/flashcard-sets/" + set + "/cards", admin, Map.of("word", WITH_NUL, "meaning", "x")).getStatus());
        assertTrue(out.values().stream().allMatch(v -> v < 500), out.toString());
    }

    // ---- xóa phần học có bộ đề thi ẩn ----

    @Test
    void deletingASectionWithAHiddenExamIsNotAServerError() throws Exception {
        long section = insert("topic_sections", Map.of("topic_id", first, "title", "Phần", "sort_order", 0));
        insert("question_banks", Map.of("topic_id", first, "title", "Thi", "is_trial", false, "status", "DRAFT", "mode", "EXAM", "section_id", section));
        int version = count("select layout_version from topics where id = ?", first);
        var r = call("PUT", CMS + "/topics/" + first + "/layout", staff("TEACHER"), Map.of("version", version, "sections", List.of(),
                "unsectioned", List.of(Map.of("kind", "LESSON", "id", lesson1))));
        assertTrue(r.getStatus() < 500, r.getStatus() + " " + r.getContentAsString());
        assertFalse(r.getContentAsString().contains("Thi"));
    }

    // ---- N+1 ----

    @Test
    void audioOfStepsIsLoadedInOneQuery() throws Exception {
        var one = queriesToOpen(publishedSteps(first, List.of(reading(1))));
        var many = queriesToOpen(publishedSteps(first, List.of(reading(20), reading(20))));
        assertTrue(many - one <= 1, "1 audio: " + one + " câu SQL, 40 audio: " + many);
    }

    private long queriesToOpen(long lesson) throws Exception {
        var s = learner();
        var log = (Logger) LoggerFactory.getLogger(JdbcTemplate.class);
        var seen = new ListAppender<ILoggingEvent>();
        seen.start();
        var before = log.getLevel();
        log.setLevel(Level.DEBUG);
        log.addAppender(seen);
        try {
            assertEquals(200, call("GET", "/api/lessons/" + lesson + "/steps", s, null).getStatus());
        } finally {
            log.detachAppender(seen);
            log.setLevel(before);
        }
        return List.copyOf(seen.list).stream().filter(e -> e.getFormattedMessage().contains("media_assets")).count();
    }

    // ---- dữ liệu ----

    private Map<String, Object> reading(int lines) {
        var rows = new ArrayList<Map<String, Object>>();
        for (int i = 0; i < lines; i++) {
            long audio = insert("media_assets", Map.of("kind", "AUDIO", "status", "READY", "storage_key", "media/" + UUID.randomUUID(),
                    "mime", "audio/mpeg", "size_bytes", 10L, "duration_ms", 40, "uploaded_by", admin.id()));
            rows.add(Map.of("text", "Hi " + i, "translation", "Chào", "audioId", audio));
        }
        return Map.of("type", "BILINGUAL_READING", "content", Map.of("lines", rows));
    }

    private static Map<String, Object> fill() {
        return Map.of("type", "QUICK_PRACTICE", "content", Map.of("title", "Luyện", "questions", List.of(Map.of("id", "f", "kind", "FILL_BLANK",
                "prompt", "He ___", "hint", "gợi ý", "explanation", "vì", "answer", List.of("goes"), "options", List.of()))));
    }

    private long publishedSteps(long topic, List<Map<String, Object>> steps) throws Exception {
        long id = body(call("POST", CMS + "/topics/" + topic + "/lessons", admin, Map.of("type", "GRAMMAR", "title", "Bước", "presentation", "STEPS",
                "estimatedMinutes", 5, "learningObjective", "Mục tiêu"))).get("id").asLong();
        var saved = call("PUT", CMS + "/lessons/" + id + "/steps", admin, Map.of("version", 0, "steps", steps));
        assertEquals(200, saved.getStatus(), saved.getContentAsString());
        assertEquals(200, call("POST", CMS + "/lessons/" + id + "/publish", admin, null).getStatus());
        return id;
    }

    private long publishedSet(long topic) throws Exception {
        long set = body(call("POST", CMS + "/topics/" + topic + "/flashcard-sets", admin,
                Map.of("title", "Bộ", "sectionId", section(topic)))).at("/set/id").asLong();
        call("POST", CMS + "/flashcard-sets/" + set + "/cards", admin, Map.of("word", "apple", "meaning", "táo"));
        var r = call("POST", CMS + "/flashcard-sets/" + set + "/publish", admin, null);
        assertEquals(200, r.getStatus(), r.getContentAsString());
        return set;
    }

    private long section(long topic) {
        return insert("topic_sections", Map.of("topic_id", topic, "title", "Từ vựng", "sort_order", count("select count(*) from topic_sections where topic_id = ?", topic)));
    }

    private void done(Account s, long lesson) {
        jdbc.update("insert into lesson_progress (user_id, lesson_id, watched_sec, completed_at) values (?, ?, 60, now())", s.id(), lesson);
    }

    private long topic(int order) {
        return insert("topics", Map.of("level_id", level, "title", "Unit " + order, "is_free_trial", false, "status", "PUBLISHED", "sort_order", order));
    }

    private long video(long topic) {
        return insert("lessons", Map.of("topic_id", topic, "type", "VOCABULARY", "title", "Bài", "status", "PUBLISHED",
                "video_source", "YOUTUBE", "video_ref", "abc", "duration_sec", 60));
    }

    private Account learner() throws Exception {
        var s = student(0);
        jdbc.update("insert into user_course_enrollments (user_id, course_id, status, starts_at) values (?, ?, 'ACTIVE', ?)",
                s.id(), course, OffsetDateTime.parse("2020-01-01T00:00:00Z"));
        return s;
    }

    private Account staff(String role) throws Exception {
        var u = register(newEmail(), PASSWORD);
        jdbc.update("insert into user_roles (user_id, role_id) select ?, id from roles where code = ?", u.id(), role);
        return login(u.email(), PASSWORD);
    }

    private JsonNode body(MockHttpServletResponse r) throws Exception {
        assertTrue(r.getStatus() < 300, r.getStatus() + " " + r.getContentAsString());
        return json.readTree(r.getContentAsString());
    }

    private MockHttpServletResponse call(String method, String url, Account who, Object body) throws Exception {
        var req = MockMvcRequestBuilders.request(HttpMethod.valueOf(method), url);
        if (body != null) {
            req.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
        }
        var r = send(req, who.accessToken()).andReturn().getResponse();
        r.setCharacterEncoding("UTF-8");
        return r;
    }
}
