package com.pps.smartenglish.lms;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.ai.AiTestSupport;
import com.pps.smartenglish.lms.service.VocabSessionCleanupJob;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** FR-LMS-08 (D-272): phiên luyện từ qua API. Luật sinh câu xem VocabSessionPlannerTest. */
class VocabPracticeTest extends AiTestSupport {

    private static final String[] WORDS = {"apple", "river", "chair", "window", "garden", "yellow", "doctor", "winter", "bridge", "pencil"};

    @Autowired VocabSessionCleanupJob cleanup;

    private long course;
    private long levelId;
    private long topic;
    private long set;
    private Account learner;

    private record Reply(int status, JsonNode body) {}

    @BeforeEach
    void setUp() throws Exception {
        course = insert("courses", Map.of("slug", "vp-" + UUID.randomUUID(), "title", "Khóa", "status", "PUBLISHED",
                "target_type", "IELTS", "sequential", true));
        levelId = insert("course_levels", Map.of("course_id", course, "code", "A", "title", "Level A", "status", "PUBLISHED"));
        topic = topic(0);
        set = newSet(topic, 10);
        learner = enrolled();
        flipAll(learner, set);
    }

    private long topic(int order) {
        return insert("topics", Map.of("level_id", levelId, "title", "Unit " + order, "is_free_trial", false,
                "status", "PUBLISHED", "sort_order", order));
    }

    private long newSet(long inTopic, int cards) {
        long id = insert("flashcard_sets", Map.of("topic_id", inTopic, "title", "Bộ thẻ", "status", "PUBLISHED", "practice_enabled", true));
        for (int i = 0; i < cards; i++) {
            insert("flashcards", Map.of("set_id", id, "word", i < WORDS.length ? WORDS[i] : "word" + i, "meaning", "nghĩa " + i, "sort_order", i));
        }
        return id;
    }

    private Account enrolled() throws Exception {
        var s = student(0);
        jdbc.update("insert into user_course_enrollments (user_id, course_id, status, starts_at) values (?, ?, 'ACTIVE', ?)",
                s.id(), course, OffsetDateTime.parse("2020-01-01T00:00:00Z"));
        return s;
    }

    private void flipAll(Account who, long setId) {
        jdbc.update("insert into flashcard_set_progress (set_id, user_id, completed_at) values (?, ?, now())", setId, who.id());
        jdbc.update("insert into flashcard_progress (set_id, user_id, card_id, flipped) select set_id, ?, id, true from flashcards where set_id = ?",
                who.id(), setId);
    }

    private Reply raw(String method, String url, Account who, Object body) throws Exception {
        var req = MockMvcRequestBuilders.request(HttpMethod.valueOf(method), url);
        if (body != null) {
            req.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
        }
        var res = send(req, who.accessToken()).andReturn().getResponse();
        return new Reply(res.getStatus(), json.readTree(res.getContentAsString()));
    }

    private JsonNode ok(String method, String url, Account who, Object body) throws Exception {
        var r = raw(method, url, who, body);
        assertEquals(200, r.status(), url + " " + r.body());
        return r.body();
    }

    private void refused(int status, String code, Reply r) {
        assertEquals(status, r.status(), r.body().toString());
        assertEquals(code, r.body().at("/error/code").asText());
    }

    private String startUrl() {
        return "/api/me/flashcard-sets/" + set + "/practice";
    }

    private JsonNode start() throws Exception {
        return ok("POST", startUrl(), learner, null);
    }

    private static String url(JsonNode session) {
        return "/api/me/vocab-practices/" + session.get("id").asLong();
    }

    /** Câu trả lời đúng hoặc sai, tính từ CSDL như người đã thuộc bài. */
    private Map<String, Object> reply(JsonNode q, boolean right) {
        Map<String, Object> answer = new HashMap<>();
        switch (q.get("kind").asText()) {
            case "MATCH" -> {
                Map<String, Integer> pairs = new HashMap<>();
                q.get("items").forEach(i -> pairs.put(i.get("id").asText(), option(q, meaning(i.get("text").asText()), true)));
                if (!right) {
                    int first = pairs.get("1");
                    pairs.put("1", pairs.get("2"));
                    pairs.put("2", first);
                }
                answer.put("matches", pairs);
            }
            case "SPELL" -> {
                String word = jdbc.queryForObject("select word from flashcards where set_id = ? and meaning = ?", String.class, set, q.get("meaning").asText());
                List<Integer> order = new ArrayList<>();
                for (char c : word.toCharArray()) {
                    for (var o : q.get("options")) {
                        if (o.get("text").asText().equals(String.valueOf(c)) && !order.contains(o.get("id").asInt())) {
                            order.add(o.get("id").asInt());
                            break;
                        }
                    }
                }
                answer.put("order", right ? order : order.reversed());
            }
            default -> answer.put("option", option(q, meaning(q.get("word").asText()), right));
        }
        return Map.of("questionId", q.get("id").asInt(), "answer", answer);
    }

    private String meaning(String word) {
        return jdbc.queryForObject("select meaning from flashcards where set_id = ? and word = ?", String.class, set, word);
    }

    private static int option(JsonNode q, String text, boolean same) {
        for (var o : q.get("options")) {
            if (o.get("text").asText().equals(text) == same) {
                return o.get("id").asInt();
            }
        }
        throw new AssertionError(q.toString());
    }

    /** Làm hết phiên, trả phản hồi cuối. wrongFirst: sai câu một từ đầu tiên. */
    private JsonNode finish(JsonNode session, boolean wrongFirst) throws Exception {
        List<JsonNode> queue = new ArrayList<>();
        session.get("questions").forEach(queue::add);
        boolean wrong = wrongFirst;
        JsonNode last = null;
        for (int i = 0; i < queue.size(); i++) {
            var q = queue.get(i);
            boolean miss = wrong && !q.get("kind").asText().equals("MATCH");
            last = ok("POST", url(session) + "/answers", learner, reply(q, !miss));
            assertEquals(!miss, last.at("/result/correct").asBoolean(), last.toString());
            wrong = wrong && !miss;
            last.get("retries").forEach(queue::add);
            assertEquals(i == queue.size() - 1, last.has("summary"));
        }
        return last;
    }

    @Test
    void fullSessionScoresFirstTriesRetriesOnceAndGrantsXpOnce() throws Exception {
        assertEquals("{\"available\":true,\"openSession\":false}", ok("GET", "/api/me/flashcard-sets/" + set, learner, null).get("practice").toString());
        int openings = count("select count(*) from flashcard_set_progress where completed_at is not null and user_id = ?", learner.id());
        var session = start();
        assertEquals(7, session.get("questions").size());
        assertTrue(ok("GET", "/api/me/flashcard-sets/" + set, learner, null).at("/practice/openSession").asBoolean());

        var summary = finish(session, true).get("summary");
        assertEquals(9, summary.get("correctWords").asInt(), "câu hỏi lại không sửa điểm");
        assertEquals(10, summary.get("totalWords").asInt());
        assertEquals(1, summary.get("wrongWords").size());
        assertTrue(summary.get("first").asBoolean());
        assertEquals(summary, ok("GET", url(session), learner, null).get("summary"));
        assertEquals(10, ok("GET", "/api/me/xp/flashcard-sets/" + set, learner, null).get("xp").asInt());
        awaitPostCommit();
        assertEquals(1, count("select count(*) from activity_days where user_id = ?", learner.id()));
        assertEquals(openings, count("select count(*) from flashcard_set_progress where completed_at is not null and user_id = ?", learner.id()));

        String missed = summary.at("/wrongWords/0/word").asText();
        assertEquals(0, count("select correct_count from vocab_card_stats s join flashcards f on f.id = s.card_id where user_id = ? and word = ?",
                learner.id(), missed));
        var second = start();
        assertNotEquals(session.get("id"), second.get("id"));
        assertTrue(second.toString().contains("SPELL"), "từ đã đúng một lần lên bậc 2");
        assertFalse(finish(second, false).at("/summary/first").asBoolean());
        awaitPostCommit();
        assertEquals(10, count("select sum(xp) from xp_events where user_id = ? and source = 'VOCAB_PRACTICE'", learner.id()));
    }

    @Test
    void answersStayHiddenUntilAnsweredAndRepeatsChangeNothing() throws Exception {
        var session = start();
        var fields = new HashSet<String>();
        session.get("questions").forEach(q -> q.fieldNames().forEachRemaining(fields::add));
        assertEquals(java.util.Set.of("id", "kind", "retry", "word", "items", "options"), fields, "không có đáp án, mã thẻ");
        assertFalse(session.toString().contains("cardId") || session.toString().contains("\"key\""));

        var q = session.get("questions").get(1);
        var wrong = ok("POST", url(session) + "/answers", learner, reply(q, false));
        var again = ok("POST", url(session) + "/answers", learner, reply(q, true));
        assertEquals(wrong, again, "gửi lại nhận kết quả đã lưu");
        assertEquals(1, wrong.get("retries").size());
        var resumed = start();
        assertEquals(session.get("id"), resumed.get("id"));
        assertEquals(8, resumed.get("questions").size());
        assertEquals(wrong.get("result"), resumed.get("questions").get(1).get("result"));
        assertFalse(resumed.get("questions").get(0).has("result"));
        assertFalse(resumed.get("questions").get(7).has("result"));
    }

    @Test
    void badAnswersAndForeignSessionsAreRefused() throws Exception {
        var session = start();
        String answers = url(session) + "/answers";
        int id = session.get("questions").get(1).get("id").asInt();
        assertEquals(400, raw("POST", answers, learner, Map.of("questionId", id, "answer", Map.of("option", 99))).status());
        assertEquals(400, raw("POST", answers, learner, Map.of("questionId", id)).status());
        assertEquals(400, raw("POST", answers, learner, Map.of("questionId", id, "answer", Map.of("option", 1, "text", "x"))).status());
        assertEquals(400, raw("POST", answers, learner, Map.of("questionId", id, "skipped", true)).status(), "câu không có media");
        refused(404, "vocab_question_not_found", raw("POST", answers, learner, Map.of("questionId", 99, "skipped", true)));
        refused(404, "vocab_question_not_found", raw("POST", answers, learner, Map.of()));
        assertEquals(0, count("select count(*) from vocab_card_stats where user_id = ?", learner.id()));

        var other = enrolled();
        refused(404, "vocab_session_not_found", raw("GET", url(session), other, null));
        refused(404, "vocab_session_not_found", raw("POST", answers, other, reply(session.get("questions").get(1), true)));
        refused(409, "vocab_practice_not_ready", raw("POST", startUrl(), other, null));
        refused(403, "lesson_locked", raw("POST", startUrl(), student(0), null));
    }

    @Test
    void accessIsCheckedOnEveryRequest() throws Exception {
        var session = start();
        var body = reply(session.get("questions").get(1), true);
        jdbc.update("update flashcard_sets set practice_enabled = false where id = ?", set);
        refused(409, "vocab_practice_closed", raw("GET", url(session), learner, null));
        refused(409, "vocab_practice_closed", raw("POST", url(session) + "/answers", learner, body));
        assertFalse(ok("GET", "/api/me/flashcard-sets/" + set, learner, null).at("/practice/available").asBoolean());
        jdbc.update("update flashcard_sets set practice_enabled = true, status = 'DRAFT' where id = ?", set);
        assertEquals(404, raw("GET", url(session), learner, null).status());
        jdbc.update("update flashcard_sets set status = 'PUBLISHED' where id = ?", set);
        ok("GET", url(session), learner, null); // bật lại thì làm tiếp
        jdbc.update("update user_course_enrollments set expires_at = ? where user_id = ?", OffsetDateTime.parse("2020-02-01T00:00:00Z"), learner.id());
        refused(403, "lesson_locked", raw("POST", url(session) + "/answers", learner, body));

        set = newSet(topic(1), 10);
        learner = enrolled();
        flipAll(learner, set);
        refused(403, "unit_locked", raw("POST", startUrl(), learner, null));
    }

    @Test
    void editingCardsDoesNotBreakAnOpenSession() throws Exception {
        var session = start();
        var replies = new ArrayList<Map<String, Object>>();
        session.get("questions").forEach(q -> replies.add(reply(q, true)));
        jdbc.update("update flashcards set word = 'changed', meaning = 'đổi' where set_id = ? and sort_order < 5", set);
        jdbc.update("delete from flashcards where set_id = ? and sort_order >= 5", set);
        JsonNode last = null;
        for (var r : replies) {
            last = ok("POST", url(session) + "/answers", learner, r);
        }
        assertEquals(10, last.at("/summary/correctWords").asInt());
        assertEquals(5, count("select count(*) from vocab_card_stats where user_id = ?", learner.id()), "thẻ đã xóa không ghi");
        assertFalse(ok("GET", "/api/me/flashcard-sets/" + set, learner, null).at("/practice/available").asBoolean(), "còn 5 thẻ trùng nghĩa");
        refused(409, "vocab_practice_too_few", raw("POST", startUrl(), learner, null));
    }

    @Test
    void brokenMediaCanBeSkippedWithoutCounting() throws Exception {
        long asset = insert("media_assets", mediaAsset());
        jdbc.update("update flashcards set audio_asset_id = ? where set_id = ? and sort_order = 0", asset, set);
        jdbc.update("insert into vocab_card_stats select ?, id, 1, true, now() from flashcards where set_id = ?", learner.id(), set);
        JsonNode session;
        JsonNode listen;
        do { // bậc 2 của thẻ này có hai dạng, chọn ngẫu nhiên
            jdbc.update("delete from vocab_practice_sessions where user_id = ?", learner.id());
            session = start();
            listen = null;
            for (var q : session.get("questions")) {
                listen = q.get("kind").asText().equals("LISTEN_CHOICE") ? q : listen;
            }
        } while (listen == null);
        assertFalse(listen.has("word"));
        var skipped = ok("POST", url(session) + "/answers", learner, Map.of("questionId", listen.get("id").asInt(), "skipped", true));
        assertFalse(skipped.get("result").has("correct"));
        assertEquals(0, skipped.get("retries").size());
        JsonNode last = null;
        for (var q : session.get("questions")) {
            last = q == listen ? last : ok("POST", url(session) + "/answers", learner, reply(q, true));
        }
        assertEquals(9, last.at("/summary/totalWords").asInt());
        assertEquals(1, count("select correct_count from vocab_card_stats s join flashcards f on f.id = s.card_id where user_id = ? and f.sort_order = 0 and f.set_id = ?",
                learner.id(), set));
    }

    private Map<String, Object> mediaAsset() {
        return Map.of("kind", "AUDIO", "status", "READY", "storage_key", "a/" + UUID.randomUUID() + ".mp3", "uploaded_by", learner.id());
    }

    @Test
    void concurrentRequestsMakeOneSessionAndCountOnce() throws Exception {
        var starts = together(() -> raw("POST", startUrl(), learner, null));
        assertEquals(List.of(200, 200, 200, 200), starts.stream().map(Reply::status).toList());
        assertEquals(1, count("select count(*) from vocab_practice_sessions where user_id = ?", learner.id()));
        var session = starts.getFirst().body();
        var body = reply(session.get("questions").get(1), true);
        var answers = together(() -> raw("POST", url(session) + "/answers", learner, body));
        assertEquals(1, new HashSet<>(answers).size(), "cùng một kết quả");
        assertEquals(1, count("select sum(correct_count) from vocab_card_stats where user_id = ?", learner.id()));
    }

    private static <T> List<T> together(Callable<T> call) throws Exception {
        var barrier = new CyclicBarrier(4);
        try (var pool = Executors.newFixedThreadPool(4)) {
            var futures = new ArrayList<java.util.concurrent.Future<T>>();
            for (int i = 0; i < 4; i++) {
                futures.add(pool.submit(() -> {
                    barrier.await();
                    return call.call();
                }));
            }
            var out = new ArrayList<T>();
            for (var f : futures) {
                out.add(f.get());
            }
            return out;
        }
    }

    @Test
    void oldOpenSessionIsReplacedAndCleanupKeepsStats() throws Exception {
        var old = start();
        ok("POST", url(old) + "/answers", learner, reply(old.get("questions").get(1), true));
        jdbc.update("update vocab_practice_sessions set created_at = now() - interval '8 days' where id = ?", old.get("id").asLong());
        refused(409, "vocab_session_expired", raw("GET", url(old), learner, null));
        refused(409, "vocab_session_expired", raw("POST", url(old) + "/answers", learner, reply(old.get("questions").get(0), true)));
        var fresh = start();
        assertNotEquals(old.get("id"), fresh.get("id"));

        jdbc.update("update vocab_practice_sessions set finished_at = now() - interval '31 days' where id = ?", old.get("id").asLong());
        jdbc.update("update vocab_practice_sessions set created_at = now() - interval '8 days' where id = ?", fresh.get("id").asLong());
        assertTrue(cleanup.tick() >= 1);
        assertEquals(0, count("select count(*) from vocab_practice_sessions where id = ?", old.get("id").asLong()));
        assertEquals(1, count("select count(*) from vocab_practice_sessions where id = ? and status = 'EXPIRED'", fresh.get("id").asLong()));
        assertEquals(1, count("select count(*) from vocab_card_stats where user_id = ?", learner.id()));
    }

    @Test
    void queryCountDoesNotGrowWithCards() throws Exception {
        int small = statements();
        set = newSet(topic, 60);
        flipAll(learner, set);
        assertEquals(small, statements());
    }

    /** Phần này đọc ghi bằng JdbcTemplate nên đếm qua log của nó, bộ đếm của Hibernate không thấy. */
    private int statements() throws Exception {
        var logger = (Logger) LoggerFactory.getLogger(JdbcTemplate.class);
        var level = logger.getLevel();
        var log = new ListAppender<ILoggingEvent>();
        log.start();
        logger.addAppender(log);
        logger.setLevel(Level.DEBUG);
        try {
            start();
        } finally {
            logger.setLevel(level);
            logger.detachAppender(log);
        }
        String thread = Thread.currentThread().getName();
        int n = (int) List.copyOf(log.list).stream()
                .filter(e -> e.getThreadName().equals(thread) && e.getMessage().startsWith("Executing prepared SQL statement")).count();
        assertTrue(n > 0);
        return n;
    }
}
