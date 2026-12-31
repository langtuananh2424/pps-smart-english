package com.pps.smartenglish.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.support.SqlCounter;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;

/**
 * D-147, D-152: danh sách phiên Viết, lượt Nói giấu kết quả đúng theo từng câu (hai câu cùng một lượt đã nộp không dùng chung kết
 * quả cổng), và số câu SQL không tăng theo số dòng.
 */
@Import(SqlCounter.class)
class HistorySealTest extends AiTestSupport {

    private long writingSession(Account u, long question, Long attempt) {
        var cols = new HashMap<String, Object>(Map.of("user_id", u.id(), "question_id", question, "turns", "[]", "status", "SUBMITTED"));
        cols.put("attempt_id", attempt);
        long session = insert("writing_sessions", cols);
        long job = insert("ai_jobs", Map.of("user_id", u.id(), "kind", "WRITING_GRADE", "status", "DONE", "input", "{}", "output", "{\"scorePercent\":70}",
                "session_id", session));
        jdbc.update("update writing_sessions set grade_job_id = ? where id = ?", job, session);
        return session;
    }

    private long speakingSubmission(Account u, long question, Long attempt) {
        var cols = new HashMap<String, Object>(Map.of("user_id", u.id(), "question_id", question, "status", "GRADED",
                "object_key", "k/" + UUID.randomUUID(), "max_seconds", 60, "max_bytes", 1000,
                "upload_expires_at", Timestamp.from(Instant.now()), "result", "{\"overall\":5.5}"));
        cols.put("attempt_id", attempt);
        return insert("speaking_submissions", cols);
    }

    private long attempt(Account u, long bank, boolean submitted) {
        var cols = new HashMap<String, Object>(Map.of("user_id", u.id(), "bank_id", bank));
        cols.put("submitted_at", submitted ? Timestamp.from(Instant.now()) : null);
        return insert("student_exercise_attempts", cols);
    }

    /** Id phiên/lượt có kết quả được trả về trong danh sách. */
    private Map<Long, Boolean> shown(Account u, String url, String id, String result) throws Exception {
        var body = getJson(url, u).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        var out = new HashMap<Long, Boolean>();
        json.readTree(body).get("data").forEach(n -> out.put(n.get(id).asLong(), n.hasNonNull(result)));
        return out;
    }

    /** Lượt đã nộp có hai câu Viết và hai câu Nói; câu "open" của mỗi loại đang nằm thêm trong một lượt Luyện thêm chưa nộp. */
    private void sealIsPerQuestion(boolean openFirst) throws Exception {
        var u = student(5);
        long bank = bank(true);
        long wOpen = writingQuestion(bank);
        long wFree = writingQuestion(bank);
        long sOpen = question(bank, "SPEAKING", 3, "Trip", "{\"part\":1,\"prompt\":\"Trip\"}", "{}");
        long sFree = question(bank, "SPEAKING", 4, "Food", "{\"part\":1,\"prompt\":\"Food\"}", "{}");
        long done = attempt(u, bank, true);
        long extra = attempt(u, bank(true), false);
        jdbc.update("insert into attempt_questions (attempt_id, question_id, sort_order) values (?, ?, 0), (?, ?, 1)", extra, wOpen, extra, sOpen);

        long w1 = writingSession(u, openFirst ? wOpen : wFree, done);
        long w2 = writingSession(u, openFirst ? wFree : wOpen, done);
        long s1 = speakingSubmission(u, openFirst ? sOpen : sFree, done);
        long s2 = speakingSubmission(u, openFirst ? sFree : sOpen, done);

        assertEquals(Map.of(w1, !openFirst, w2, openFirst), shown(u, "/api/me/writing", "sessionId", "scorePercent"));
        assertEquals(Map.of(s1, !openFirst, s2, openFirst), shown(u, "/api/me/speaking", "id", "result"));
    }

    @Test
    void openQuestionStaysHiddenWhenItComesFirst() throws Exception {
        sealIsPerQuestion(true);
    }

    @Test
    void openQuestionStaysHiddenWhenItComesLast() throws Exception {
        sealIsPerQuestion(false);
    }

    private long assignment(Account u, long bank, boolean cancelled) {
        long course = jdbc.queryForObject("select lv.course_id from question_banks b join topics t on t.id = b.topic_id "
                + "join course_levels lv on lv.id = t.level_id where b.id = ?", Long.class, bank);
        long cls = insert("classes", Map.of("course_id", course, "name", "Lớp", "starts_on", LocalDate.now(), "ends_on",
                LocalDate.now().plusDays(30), "mode", "ONLINE", "capacity", 20));
        return insert("assignments", Map.of("class_id", cls, "bank_id", bank, "due_at", Timestamp.from(Instant.now()),
                "status", cancelled ? "CANCELLED" : "ACTIVE", "created_by", u.id()));
    }

    /**
     * D-153: phiên tự luyện của câu đang nằm trong lượt chưa nộp của bài giao. Bài đã hủy thì lượt đóng băng, không còn giấu;
     * bài còn hiệu lực thì giấu. extraSet: câu nằm trong lượt Luyện thêm thay vì lượt của chính bộ đó.
     */
    private void openAssignmentAttempt(boolean extraSet, boolean cancelled) throws Exception {
        var u = student(5);
        long bank = bank(true);
        long w = writingQuestion(bank);
        long s = question(bank, "SPEAKING", 2, "Trip", "{\"part\":1,\"prompt\":\"Trip\"}", "{}");
        long attemptBank = extraSet ? bank(true) : bank;
        long attempt = attempt(u, attemptBank, false);
        jdbc.update("update student_exercise_attempts set assignment_id = ? where id = ?", assignment(u, attemptBank, cancelled), attempt);
        if (extraSet) {
            jdbc.update("insert into attempt_questions (attempt_id, question_id, sort_order) values (?, ?, 0), (?, ?, 1)", attempt, w, attempt, s);
        }
        long session = writingSession(u, w, null);
        long submission = speakingSubmission(u, s, null);

        assertEquals(Map.of(session, cancelled), shown(u, "/api/me/writing", "sessionId", "scorePercent"));
        assertEquals(Map.of(submission, cancelled), shown(u, "/api/me/speaking", "id", "result"));
        assertEquals(cancelled, detail(u, "/api/writing/sessions/" + session).hasNonNull("grade"));
        assertEquals(cancelled, detail(u, "/api/speaking/submissions/" + submission).hasNonNull("result"));
    }

    private JsonNode detail(Account u, String url) throws Exception {
        return json.readTree(getJson(url, u).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
    }

    @Test
    void cancelledAssignmentAttemptDoesNotHide() throws Exception {
        openAssignmentAttempt(false, true);
    }

    @Test
    void activeAssignmentAttemptHides() throws Exception {
        openAssignmentAttempt(false, false);
    }

    @Test
    void cancelledExtraAttemptDoesNotHide() throws Exception {
        openAssignmentAttempt(true, true);
    }

    @Test
    void activeExtraAttemptHides() throws Exception {
        openAssignmentAttempt(true, false);
    }

    /** n phiên, mỗi phiên một câu và một lượt riêng (đã nộp, đang mở, đang chờ chấm xen kẽ). */
    private long[] listQueries(int n) throws Exception {
        var u = student(5);
        var expected = new HashMap<Long, Boolean>();
        var expectedSpeaking = new HashMap<Long, Boolean>();
        for (int i = 0; i < n; i++) {
            long bank = bank(true);
            long w = writingQuestion(bank);
            long s = question(bank, "SPEAKING", 2, "Trip", "{\"part\":1,\"prompt\":\"Trip\"}", "{}");
            long attempt = attempt(u, bank, i % 3 != 1);
            if (i % 3 == 2) {
                jdbc.update("insert into ai_jobs (user_id, kind, status, attempt_id) values (?, 'REWRITE_GRADE', 'PENDING', ?)", u.id(), attempt);
            }
            expected.put(writingSession(u, w, attempt), i % 3 == 0);
            expectedSpeaking.put(speakingSubmission(u, s, attempt), i % 3 == 0);
        }
        SqlCounter.reset();
        assertEquals(expected, shown(u, "/api/me/writing", "sessionId", "scorePercent"));
        long writing = SqlCounter.count();
        SqlCounter.reset();
        assertEquals(expectedSpeaking, shown(u, "/api/me/speaking", "id", "result"));
        return new long[] {writing, SqlCounter.count()};
    }

    @Test
    void listQueryCountsDoNotGrowWithRows() throws Exception {
        long[] small = listQueries(3);
        long[] big = listQueries(9);
        System.out.println("[n+1] writing list " + small[0] + " -> " + big[0] + "; speaking list " + small[1] + " -> " + big[1]);
        assertEquals(List.of(small[0], small[1]), List.of(big[0], big[1]));
    }
}
