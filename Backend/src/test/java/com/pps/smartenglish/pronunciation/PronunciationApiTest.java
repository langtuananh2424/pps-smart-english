package com.pps.smartenglish.pronunciation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pps.smartenglish.pronunciation.config.PronunciationProperties;
import com.pps.smartenglish.support.ApiTestBase;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.SimpleJdbcInsert;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** FR-AI-05 (D-238): lưu lượt luyện phát âm từng từ, quyền theo bài, điểm cao nhất, 1 XP mỗi lượt không trần. */
class PronunciationApiTest extends ApiTestBase {

    private static final String PASSWORD = "Password123!";
    private static final String API = "/api/me/pronunciation";

    @Autowired PronunciationProperties props;

    private long insert(String table, Map<String, Object> cols) {
        return new SimpleJdbcInsert(jdbc).withTableName(table).usingGeneratedKeyColumns("id")
                .usingColumns(cols.keySet().toArray(String[]::new)).executeAndReturnKey(cols).longValue();
    }

    private long course(boolean sequential) {
        return insert("courses", Map.of("slug", "pr-" + UUID.randomUUID(), "title", "Khóa", "status", "PUBLISHED", "sequential", sequential));
    }

    private long topic(long course, boolean free, int order) {
        long lv = jdbc.queryForList("select id from course_levels where course_id = ?", Long.class, course).stream().findFirst()
                .orElseGet(() -> insert("course_levels", Map.of("course_id", course, "code", "A", "title", "Level A", "status", "PUBLISHED")));
        return insert("topics", Map.of("level_id", lv, "title", "Topic " + order, "is_free_trial", free, "status", "PUBLISHED", "sort_order", order));
    }

    private long lesson(long topic, String status) {
        return insert("lessons", Map.of("topic_id", topic, "type", "VOCABULARY", "title", "Bài", "status", status));
    }

    /** Bài PUBLISHED trong topic học thử: ai đăng nhập cũng xem được. */
    private long openLesson() {
        return lesson(topic(course(false), true, 0), "PUBLISHED");
    }

    private long glossary(long lesson, String phrase, String phones) {
        var cols = new HashMap<String, Object>(Map.of("lesson_id", lesson, "phrase", phrase, "phrase_key", phrase.toLowerCase(),
                "meaning_vi", "nghĩa", "source", "MANUAL"));
        cols.put("phones", phones);
        return insert("lesson_glossary", cols);
    }

    private void enroll(Account u, long course) {
        jdbc.update("insert into user_course_enrollments (user_id, course_id, status, starts_at, expires_at) "
                + "values (?, ?, 'ACTIVE', TIMESTAMP '2020-01-01 00:00:00', TIMESTAMP '2099-01-01 00:00:00')", u.id(), course);
    }

    private ResultActions word(Account u, Object glossaryId) throws Exception {
        return send(get(API + "/words/" + glossaryId), u.accessToken());
    }

    private ResultActions attempt(Account u, Object glossaryId, Object score) throws Exception {
        var body = new HashMap<String, Object>();
        body.put("glossaryId", glossaryId);
        body.put("score", score);
        return send(MockMvcRequestBuilders.post(API + "/attempts").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)), u.accessToken());
    }

    private long xp(Account u) {
        return jdbc.queryForObject("select xp from user_profiles where user_id = ?", Long.class, u.id());
    }

    @Test
    void attemptsKeepBestScoreCountAndGrantOneXpEachWithoutCap() throws Exception {
        long g = glossary(openLesson(), "hello", "HH AH L OW");
        var u = register(newEmail(), PASSWORD);
        long xpBefore = xp(u);
        word(u, g).andExpect(status().isOk()).andExpect(jsonPath("$.glossaryId").value(g)).andExpect(jsonPath("$.practiced").value(false))
                .andExpect(jsonPath("$.bestScore").doesNotExist()).andExpect(jsonPath("$.attempts").value(0));

        attempt(u, g, 70).andExpect(status().isOk()).andExpect(jsonPath("$.glossaryId").value(g))
                .andExpect(jsonPath("$.bestScore").value(70)).andExpect(jsonPath("$.attempts").value(1)).andExpect(jsonPath("$.xp").value(1));
        attempt(u, g, 40).andExpect(status().isOk()).andExpect(jsonPath("$.bestScore").value(70))
                .andExpect(jsonPath("$.attempts").value(2)).andExpect(jsonPath("$.xp").value(1));
        attempt(u, g, 95).andExpect(status().isOk()).andExpect(jsonPath("$.bestScore").value(95))
                .andExpect(jsonPath("$.attempts").value(3)).andExpect(jsonPath("$.xp").value(1));
        // điểm 0 vẫn được 1 XP: XP không theo điểm (D-238)
        attempt(u, g, 0).andExpect(status().isOk()).andExpect(jsonPath("$.bestScore").value(95)).andExpect(jsonPath("$.xp").value(1));

        word(u, g).andExpect(jsonPath("$.practiced").value(true)).andExpect(jsonPath("$.bestScore").value(95))
                .andExpect(jsonPath("$.attempts").value(4));
        assertEquals(4, count("select count(*) from word_pronunciation_attempts where user_id = ? and glossary_id = ?", u.id(), g));
        assertEquals(4, count("select count(*) from xp_events where user_id = ? and source = 'PRONUNCIATION' and xp = 1 "
                + "and attempt_id is null", u.id()));
        assertEquals(xpBefore + 4, xp(u));
        assertEquals(0, count("select count(*) from activity_days where user_id = ?", u.id()), "chưa quyết định tính ngày học");
    }

    @Test
    void anotherUsersProgressIsNotVisible() throws Exception {
        long g = glossary(openLesson(), "hello", "HH AH L OW");
        var a = register(newEmail(), PASSWORD);
        var b = register(newEmail(), PASSWORD);
        attempt(a, g, 88).andExpect(status().isOk());
        word(b, g).andExpect(status().isOk()).andExpect(jsonPath("$.practiced").value(false)).andExpect(jsonPath("$.attempts").value(0));
        attempt(b, g, 10).andExpect(jsonPath("$.bestScore").value(10)).andExpect(jsonPath("$.attempts").value(1));
        word(a, g).andExpect(jsonPath("$.bestScore").value(88)).andExpect(jsonPath("$.attempts").value(1));
    }

    @Test
    void lessonTheLearnerCannotViewIsRejectedWithTheLessonPlayerRules() throws Exception {
        long paidCourse = course(false);
        long paid = glossary(lesson(topic(paidCourse, false, 0), "PUBLISHED"), "hello", "HH AH L OW");
        var u = register(newEmail(), PASSWORD);
        word(u, paid).andExpect(status().isForbidden()).andExpect(jsonPath("$.error.code").value("lesson_locked"));
        attempt(u, paid, 80).andExpect(status().isForbidden()).andExpect(jsonPath("$.error.code").value("lesson_locked"));
        assertEquals(0, count("select count(*) from word_pronunciation_attempts where user_id = ?", u.id()));
        assertEquals(0, count("select count(*) from xp_events where user_id = ? and source = 'PRONUNCIATION'", u.id()));

        enroll(u, paidCourse);
        attempt(u, paid, 80).andExpect(status().isOk()).andExpect(jsonPath("$.attempts").value(1));

        // học tuần tự: unit sau khóa đến khi unit trước xong
        long seq = course(true);
        long topicA = topic(seq, false, 0);
        lesson(topicA, "PUBLISHED");
        long locked = glossary(lesson(topic(seq, false, 1), "PUBLISHED"), "world", "W ER L D");
        enroll(u, seq);
        attempt(u, locked, 50).andExpect(status().isForbidden()).andExpect(jsonPath("$.error.code").value("unit_locked"));
        word(u, locked).andExpect(status().isForbidden());

        // bài chưa phát hành: như trình phát bài, 404
        long draft = glossary(lesson(topic(course(false), true, 0), "DRAFT"), "hello", "HH AH L OW");
        attempt(u, draft, 50).andExpect(status().isNotFound()).andExpect(jsonPath("$.error.code").value("lesson_not_found"));
        assertEquals(1, count("select count(*) from word_pronunciation_attempts where user_id = ?", u.id()));
    }

    @Test
    void validationMissingEntriesAndWordsWithoutPhones() throws Exception {
        long ls = openLesson();
        long g = glossary(ls, "hello", "HH AH L OW");
        long noPhones = glossary(ls, "zzyzxq", null);
        var u = register(newEmail(), PASSWORD);

        word(u, 999_999_999L).andExpect(status().isNotFound()).andExpect(jsonPath("$.error.code").value("glossary_not_found"));
        word(u, "abc").andExpect(status().isNotFound()).andExpect(jsonPath("$.error.code").value("glossary_not_found"));
        attempt(u, 999_999_999L, 50).andExpect(status().isNotFound()).andExpect(jsonPath("$.error.code").value("glossary_not_found"));

        for (Object bad : new Object[] {101, -1, null}) {
            attempt(u, g, bad).andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.code").value("validation_failed"));
        }
        attempt(u, null, 50).andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.code").value("validation_failed"));

        word(u, noPhones).andExpect(status().isOk()).andExpect(jsonPath("$.practiced").value(false));
        attempt(u, noPhones, 50).andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("pronunciation_unavailable"));
        assertEquals(0, count("select count(*) from word_pronunciation_attempts where user_id = ?", u.id()));

        mvc.perform(get(API + "/words/" + g)).andExpect(status().isUnauthorized());
        mvc.perform(MockMvcRequestBuilders.post(API + "/attempts").contentType(MediaType.APPLICATION_JSON).content("{\"glossaryId\":" + g + ",\"score\":5}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void attemptsBeyondThePerMinuteLimitAreRejected() throws Exception {
        long g = glossary(openLesson(), "hello", "HH AH L OW");
        var u = register(newEmail(), PASSWORD);
        for (int i = 0; i < props.attemptsPerMinute(); i++) {
            attempt(u, g, i % 101).andExpect(status().isOk());
        }
        attempt(u, g, 50).andExpect(status().isTooManyRequests()).andExpect(jsonPath("$.error.code").value("rate_limited"));
        assertEquals(props.attemptsPerMinute(), count("select count(*) from word_pronunciation_attempts where user_id = ?", u.id()));
    }

    /** P0-C: lượt đồng thời không mất lượt đếm, điểm cao nhất hay XP (upsert nguyên tử). */
    @Test
    void concurrentAttemptsAreAllCounted() throws Exception {
        long g = glossary(openLesson(), "hello", "HH AH L OW");
        var u = register(newEmail(), PASSWORD);
        long xpBefore = xp(u);
        int n = 8;
        var pool = Executors.newFixedThreadPool(n);
        try {
            var gate = new CountDownLatch(1);
            List<Future<Integer>> calls = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                int score = 10 + i * 10;
                Callable<Integer> c = () -> {
                    gate.await();
                    return attempt(u, g, score).andReturn().getResponse().getStatus();
                };
                calls.add(pool.submit(c));
            }
            gate.countDown();
            for (var f : calls) {
                assertEquals(200, f.get());
            }
        } finally {
            pool.shutdownNow();
        }
        word(u, g).andExpect(jsonPath("$.attempts").value(n)).andExpect(jsonPath("$.bestScore").value(80));
        assertEquals(xpBefore + n, xp(u));
    }
}
