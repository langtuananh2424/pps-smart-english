package com.pps.smartenglish.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * Tester #303, D-147, D-152, D-153: trên dữ liệu trộn ngẫu nhiên (hạt cố định), danh sách nhiều trang, trang chi tiết và job chấm phải
 * giấu hoặc hiện kết quả y như nhau. Job chấm còn dùng đường hỏi từng câu cũ nên là chuẩn đối chiếu độc lập với bản gộp.
 */
class HistorySealTesterTest extends AiTestSupport {

    private final Random rnd = new Random(147);

    private JsonNode get(String url, Account u) throws Exception {
        return json.readTree(getJson(url, u).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
    }

    private long attempt(Account u, long bank, boolean submitted, Long assignment) {
        var cols = new HashMap<String, Object>(Map.of("user_id", u.id(), "bank_id", bank));
        cols.put("submitted_at", submitted ? Timestamp.from(Instant.now()) : null);
        cols.put("assignment_id", assignment);
        return insert("student_exercise_attempts", cols);
    }

    private long assignment(Account u, long bank, String status) {
        long course = jdbc.queryForObject("select lv.course_id from question_banks b join topics t on t.id = b.topic_id "
                + "join course_levels lv on lv.id = t.level_id where b.id = ?", Long.class, bank);
        long cls = insert("classes", Map.of("course_id", course, "name", "Lớp", "starts_on", LocalDate.now(), "ends_on",
                LocalDate.now().plusDays(30), "mode", "ONLINE", "capacity", 20));
        return insert("assignments", Map.of("class_id", cls, "bank_id", bank, "due_at", Timestamp.from(Instant.now()),
                "status", status, "created_by", u.id()));
    }

    /** Trả [id dòng, id job]. */
    private long[] row(Account u, boolean writing, long question, Long attempt) {
        var job = new HashMap<String, Object>(Map.of("user_id", u.id(), "kind", writing ? "WRITING_GRADE" : "SPEAKING_GRADE", "status", "DONE",
                "input", "{}", "output", writing ? "{\"scorePercent\":70}" : "{\"overall\":5.5}"));
        job.put("attempt_id", attempt);
        if (writing) {
            var cols = new HashMap<String, Object>(Map.of("user_id", u.id(), "question_id", question, "turns", "[]", "status", "SUBMITTED"));
            cols.put("attempt_id", attempt);
            long id = insert("writing_sessions", cols);
            job.put("session_id", id);
            long j = insert("ai_jobs", job);
            jdbc.update("update writing_sessions set grade_job_id = ? where id = ?", j, id);
            return new long[] {id, j};
        }
        long j = insert("ai_jobs", job);
        var cols = new HashMap<String, Object>(Map.of("user_id", u.id(), "question_id", question, "status", "GRADED", "object_key", "k/" + UUID.randomUUID(),
                "max_seconds", 60, "max_bytes", 1000, "upload_expires_at", Timestamp.from(Instant.now()), "result", "{\"overall\":5.5}", "job_id", j));
        cols.put("attempt_id", attempt);
        return new long[] {insert("speaking_submissions", cols), j};
    }

    @Test
    void pagedListsDetailAndJobAgree() throws Exception {
        var u = student(5);
        var stranger = student(5);
        List<long[]> writing = new ArrayList<>();
        List<long[]> speaking = new ArrayList<>();
        var writingQuestions = new ArrayList<Long>();
        var speakingQuestions = new ArrayList<Long>();
        var attempts = new ArrayList<Long>();
        for (int i = 0; i < 8; i++) {
            long bank = bank(true);
            for (int k = 0; k < 2; k++) {
                writingQuestions.add(writingQuestion(bank));
                speakingQuestions.add(question(bank, "SPEAKING", 5 + k, "Trip", "{\"part\":1,\"prompt\":\"Trip\"}", "{}"));
            }
            Long asg = i % 4 == 0 ? null : assignment(u, bank, i % 4 == 1 ? "ACTIVE" : "CANCELLED");
            attempts.add(attempt(u, bank, i % 2 == 0 || i == 7, asg));
            attempts.add(attempt(u, bank, true, null));
            attempt(stranger, bank, false, null); // lượt mở của người khác không được giấu bài của mình
        }
        for (int i = 0; i < 3; i++) { // job lần đầu đang chờ thì giấu; RUNNING để worker không nhặt
            insert("ai_jobs", Map.of("user_id", u.id(), "kind", "REWRITE_GRADE", "status", "RUNNING", "attempt_id", attempts.get(rnd.nextInt(attempts.size()))));
        }
        long extra = attempt(u, bank(true), false, null);
        jdbc.update("insert into attempt_questions (attempt_id, question_id, sort_order) values (?, ?, 0), (?, ?, 1)",
                extra, writingQuestions.get(0), extra, speakingQuestions.get(1));
        for (int i = 0; i < 40; i++) {
            Long at = rnd.nextInt(4) == 0 ? null : attempts.get(rnd.nextInt(attempts.size()));
            writing.add(row(u, true, writingQuestions.get(rnd.nextInt(16)), at));
            speaking.add(row(u, false, speakingQuestions.get(rnd.nextInt(16)), at));
        }
        check(u, "/api/me/writing", "sessionId", "scorePercent", "/api/writing/sessions/", "grade", writing);
        check(u, "/api/me/speaking", "id", "result", "/api/speaking/submissions/", "result", speaking);
        assertEquals(0, get("/api/me/writing", stranger).get("data").size());
    }

    private void check(Account u, String listUrl, String idField, String listResult, String detailUrl, String detailResult, List<long[]> rows) throws Exception {
        var listed = new HashMap<Long, Boolean>();
        String cursor = null;
        int pages = 0;
        do {
            var page = get(listUrl + "?limit=7" + (cursor == null ? "" : "&cursor=" + cursor), u);
            page.get("data").forEach(n -> listed.put(n.get(idField).asLong(), n.hasNonNull(listResult)));
            cursor = page.path("nextCursor").asText(null);
            pages++;
        } while (cursor != null && !cursor.equals("null") && pages < 20);
        assertEquals(rows.size(), listed.size());
        assertEquals(6, pages);
        for (long[] r : rows) {
            boolean job = get("/api/ai/jobs/" + r[1], u).hasNonNull("result");
            assertEquals(job, listed.get(r[0]), listUrl + " dòng " + r[0]);
            assertEquals(job, get(detailUrl + r[0], u).hasNonNull(detailResult), detailUrl + r[0]);
        }
        assertEquals(2, new HashSet<>(listed.values()).size(), "dữ liệu phải có cả dòng giấu lẫn dòng hiện");
    }

    /** Ghi nhận hành vi: phiên gắn thẳng vào lượt chưa nộp của bài đã hủy (in ra để đối chiếu, không khẳng định đúng sai). */
    @Test
    void sessionAttachedToFrozenAttempt() throws Exception {
        var u = student(5);
        long bank = bank(true);
        long q = writingQuestion(bank);
        long[] r = row(u, true, q, attempt(u, bank, false, assignment(u, bank, "CANCELLED")));
        System.out.println("[tester] phiên gắn lượt mở của bài đã hủy, hiện điểm: " + get("/api/me/writing", u).at("/data/0").hasNonNull("scorePercent")
                + " / chi tiết " + get("/api/writing/sessions/" + r[0], u).hasNonNull("grade"));
        assertTrue(r[0] > 0);
    }
}
