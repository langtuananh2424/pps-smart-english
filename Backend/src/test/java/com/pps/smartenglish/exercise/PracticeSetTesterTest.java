package com.pps.smartenglish.exercise;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pps.smartenglish.ai.AiTestSupport;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** Tester #113 (FR-EX-07, D-187): hợp đồng PATCH với web, trừ lượt AI khi đổi khóa, phân quyền, XP/thống kê, luồng soạn bộ không topic. */
class PracticeSetTesterTest extends AiTestSupport {

    @org.springframework.beans.factory.annotation.Autowired
    com.pps.smartenglish.support.FakeStorageConfig.FakeStorage storage;

    /** WAV PCM 16-bit mono 16 kHz toàn số 0. */
    private static byte[] wav(double seconds) {
        int data = (int) (seconds * 32000);
        var b = java.nio.ByteBuffer.allocate(44 + data).order(java.nio.ByteOrder.LITTLE_ENDIAN);
        b.put("RIFF".getBytes()).putInt(36 + data).put("WAVE".getBytes()).put("fmt ".getBytes()).putInt(16).putShort((short) 1)
                .putShort((short) 1).putInt(16000).putInt(32000).putShort((short) 2).putShort((short) 16).put("data".getBytes()).putInt(data);
        return b.array();
    }

    private static final String CMS = "/api/admin/cms";

    private record Course(long id, long topic) {}

    private Course course() {
        long c = insert("courses", Map.of("slug", "pst-" + UUID.randomUUID(), "title", "Khóa " + UUID.randomUUID(), "status", "PUBLISHED"));
        long lv = insert("course_levels", Map.of("course_id", c, "code", "A", "title", "Level A", "status", "PUBLISHED"));
        long t = insert("topics", Map.of("level_id", lv, "title", "Unit 1", "sort_order", 1, "is_free_trial", false, "status", "PUBLISHED"));
        return new Course(c, t);
    }

    private Account editor() throws Exception {
        var u = register(newEmail(), PASSWORD);
        jdbc.update("insert into user_roles (user_id, role_id) select ?, id from roles where code = 'EDITOR'", u.id());
        return login(u.email(), PASSWORD);
    }

    private ResultActions call(HttpMethod m, String url, Account a, Object body) throws Exception {
        var req = MockMvcRequestBuilders.request(m, url);
        if (body != null) {
            req.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
        }
        return send(req, a.accessToken());
    }

    private long create(Account cms, Map<String, Object> extra) throws Exception {
        var b = new HashMap<String, Object>(Map.of("title", "Đề " + UUID.randomUUID(), "skill", "GRAMMAR"));
        b.putAll(extra);
        return idOf(call(HttpMethod.POST, CMS + "/practice-sets", cms, b).andExpect(status().isCreated()), "id");
    }

    private void publish(Account cms, long id) throws Exception {
        call(HttpMethod.POST, CMS + "/banks/" + id + "/publish", cms, null).andExpect(status().isOk());
    }

    /** Đề đã xuất bản có một câu CHOICE_ONE (đáp án B đúng); trả [bankId, questionId, choiceĐúng]. */
    private long[] mcqSet(Account cms, Map<String, Object> extra) throws Exception {
        long id = create(cms, extra);
        long q = question(id, "CHOICE_ONE", 1, "Chọn", "{}", "{}");
        long right = insert("question_choices", Map.of("question_id", q, "label", "B", "content", "Nevertheless", "is_correct", true));
        insert("question_choices", Map.of("question_id", q, "label", "A", "content", "Therefore", "is_correct", false));
        publish(cms, id);
        return new long[] {id, q, right};
    }

    private void enroll(Account u, long course, String status) {
        jdbc.update("insert into user_course_enrollments (user_id, course_id, status, starts_at, expires_at) values (?, ?, ?, ?, null)",
                u.id(), course, status, java.sql.Timestamp.from(java.time.Instant.parse("2020-01-01T00:00:00Z")));
    }

    private ResultActions start(Account u, long bank, Object body) throws Exception {
        return postJson("/api/banks/" + bank + "/attempts", u, body);
    }

    // ---- 1. Hợp đồng PATCH: null = không đổi; clearX=true xóa trường; cờ kèm giá trị = 400 ----

    private Map<String, Object> row(long id) {
        return jdbc.queryForMap("select description, level, time_limit_sec from question_banks where id = ?", id);
    }

    @Test
    void patchClearFlagsClearFieldsAsTheWebFormSends() throws Exception {
        var cms = editor();
        var a = course();
        long id = create(cms, Map.of("description", "Mô tả cũ", "level", "B1", "timeLimitSec", 600, "courseIds", List.of(a.id())));
        // đúng body PracticeSetFormPage gửi khi sửa và để trống mô tả, trình độ, thời gian
        call(HttpMethod.PATCH, CMS + "/practice-sets/" + id, cms, Map.of("title", "Đề", "skill", "GRAMMAR", "courseIds", List.of(a.id()),
                "topicIds", List.of(), "mode", "PRACTICE", "isTrial", false,
                "clearDescription", true, "clearLevel", true, "clearTimeLimit", true))
                .andExpect(status().isOk()).andExpect(jsonPath("$.description").doesNotExist())
                .andExpect(jsonPath("$.level").doesNotExist()).andExpect(jsonPath("$.timeLimitSec").doesNotExist());
        var r = row(id);
        assertNull(r.get("description"), "mô tả phải bị xóa");
        assertNull(r.get("level"), "trình độ phải bị xóa");
        assertNull(r.get("time_limit_sec"), "giới hạn thời gian phải bị xóa");
    }

    @Test
    void patchWithNullOrAbsentFieldsLeavesThemUnchanged() throws Exception {
        var cms = editor();
        var a = course();
        long id = create(cms, Map.of("description", "Mô tả cũ", "level", "B1", "timeLimitSec", 600, "courseIds", List.of(a.id())));
        var body = new HashMap<String, Object>(Map.of("title", "Đề mới"));
        body.put("description", null);
        body.put("level", null);
        body.put("timeLimitSec", null);
        body.put("clearLevel", false);
        body.put("clearDescription", null);
        call(HttpMethod.PATCH, CMS + "/practice-sets/" + id, cms, body).andExpect(status().isOk());
        var r = row(id);
        assertEquals("Mô tả cũ", r.get("description"));
        assertEquals("B1", r.get("level"));
        assertEquals(600, ((Number) r.get("time_limit_sec")).intValue());
    }

    @Test
    void patchClearFlagTogetherWithValueIsRejectedAndChangesNothing() throws Exception {
        var cms = editor();
        var a = course();
        long id = create(cms, Map.of("title", "Đề gốc", "description", "Mô tả cũ", "level", "B1", "timeLimitSec", 600, "courseIds", List.of(a.id())));
        for (var bad : List.<Map<String, Object>>of(
                Map.of("title", "Đổi", "clearDescription", true, "description", "Mới"),
                Map.of("title", "Đổi", "clearLevel", true, "level", "A2"),
                Map.of("title", "Đổi", "clearTimeLimit", true, "timeLimitSec", 60))) {
            call(HttpMethod.PATCH, CMS + "/practice-sets/" + id, cms, bad).andExpect(status().isBadRequest());
        }
        var r = row(id);
        assertEquals("Mô tả cũ", r.get("description"));
        assertEquals("B1", r.get("level"));
        assertEquals(600, ((Number) r.get("time_limit_sec")).intValue());
        assertEquals("Đề gốc", jdbc.queryForObject("select title from question_banks where id = ?", String.class, id));
    }

    // ---- 2. Trừ lượt AI: lượt ở khóa A rồi lượt mới ở khóa B ----

    @Test
    void secondAttemptInAnotherCourseChargesThatCourseAndOldAttemptStaysLocked() throws Exception {
        var cms = editor();
        var a = course();
        var b = course();
        jdbc.update("update courses set ai_period = 'WEEK', ai_period_quota = 20 where id in (?, ?)", a.id(), b.id());
        long set = create(cms, Map.of("skill", "WRITING", "courseIds", List.of(a.id(), b.id())));
        long wq = writingQuestion(set);
        publish(cms, set);
        var u = student(5);
        enroll(u, a.id(), "ACTIVE");
        enroll(u, b.id(), "ACTIVE");

        long attemptA = idOf(start(u, set, Map.of("courseId", a.id())).andExpect(status().isCreated()), "id");
        guard.resetRateLimit(u.id());
        long sA = idOf(postJson("/api/writing/sessions", u, Map.of("questionId", wq, "attemptId", attemptA)).andExpect(status().isCreated()), "sessionId");
        postJson("/api/writing/sessions/" + sA + "/submit", u, Map.of("finalText", "Online learning is flexible and cheap."),
                UUID.randomUUID().toString()).andExpect(status().isAccepted());
        postJson("/api/attempts/" + attemptA + "/submit", u, Map.of("answers", List.of())).andExpect(status().isOk());

        long attemptB = idOf(start(u, set, Map.of("courseId", b.id())).andExpect(status().isCreated()), "id");
        guard.resetRateLimit(u.id());
        long sB = idOf(postJson("/api/writing/sessions", u, Map.of("questionId", wq, "attemptId", attemptB)).andExpect(status().isCreated()), "sessionId");
        postJson("/api/writing/sessions/" + sB + "/submit", u, Map.of("finalText", "Classroom learning gives more interaction."),
                UUID.randomUUID().toString()).andExpect(status().isAccepted());

        assertEquals(1, count("select used from ai_period_usage where user_id = ? and course_id = ?", u.id(), a.id()));
        assertEquals(1, count("select used from ai_period_usage where user_id = ? and course_id = ?", u.id(), b.id()));
        assertEquals(5, balance(u));
        // lượt A đã nộp: không mở phiên mới, không trừ thêm
        guard.resetRateLimit(u.id());
        postJson("/api/writing/sessions", u, Map.of("questionId", wq, "attemptId", attemptA)).andExpect(status().is4xxClientError());
        assertEquals(1, count("select used from ai_period_usage where user_id = ? and course_id = ?", u.id(), a.id()));
    }

    /** Câu Viết/Nói của đề luyện tập chỉ làm trong lượt: mở phiên không attemptId thì 409, không tạo phiên, không trừ lượt. */
    @Test
    void standaloneWritingOrSpeakingOnPracticeSetIsRejectedWith409() throws Exception {
        var cms = editor();
        var a = course();
        jdbc.update("update courses set ai_period = 'WEEK', ai_period_quota = 20 where id = ?", a.id());
        long set = create(cms, Map.of("skill", "WRITING", "courseIds", List.of(a.id())));
        long wq = writingQuestion(set);
        long sq = question(set, "SPEAKING", 2, "Describe a trip.", "{\"part\":1,\"prompt\":\"Describe a trip.\"}", "{}");
        publish(cms, set);
        var u = student(5);
        enroll(u, a.id(), "ACTIVE");
        guard.resetRateLimit(u.id());
        postJson("/api/writing/sessions", u, Map.of("questionId", wq)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("practice_set_attempt_required"));
        guard.resetRateLimit(u.id());
        postJson("/api/speaking/submissions", u, Map.of("questionId", sq)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("practice_set_attempt_required"));
        assertEquals(0, count("select count(*) from writing_sessions where user_id = ?", u.id()));
        assertEquals(0, count("select count(*) from speaking_submissions where user_id = ?", u.id()));
        assertEquals(5, balance(u));
        assertEquals(0, count("select coalesce(sum(used), 0) from ai_period_usage where user_id = ?", u.id()));
    }

    /** Bảo mật: lượt của người khác, hay lượt của đề khác, không dùng làm attemptId cho phiên Viết/Nói. */
    @Test
    void foreignOrMismatchedAttemptIdIsRejectedForWritingAndSpeaking() throws Exception {
        var cms = editor();
        var a = course();
        jdbc.update("update courses set ai_period = 'WEEK', ai_period_quota = 20 where id = ?", a.id());
        long set = create(cms, Map.of("skill", "WRITING", "courseIds", List.of(a.id())));
        long wq = writingQuestion(set);
        long sq = question(set, "SPEAKING", 2, "Describe a trip.", "{\"part\":1,\"prompt\":\"Describe a trip.\"}", "{}");
        publish(cms, set);
        long other = mcqSet(cms, Map.of("courseIds", List.of(a.id())))[0];
        var owner = student(5);
        var mallory = student(5);
        enroll(owner, a.id(), "ACTIVE");
        enroll(mallory, a.id(), "ACTIVE");
        long ownersAttempt = idOf(start(owner, set, Map.of("courseId", a.id())).andExpect(status().isCreated()), "id");
        long malloryOther = idOf(start(mallory, other, Map.of("courseId", a.id())).andExpect(status().isCreated()), "id");
        for (var body : List.<Map<String, Object>>of(Map.of("questionId", wq, "attemptId", ownersAttempt))) {
            guard.resetRateLimit(mallory.id());
            postJson("/api/writing/sessions", mallory, body).andExpect(status().isNotFound());
        }
        guard.resetRateLimit(mallory.id());
        postJson("/api/speaking/submissions", mallory, Map.of("questionId", sq, "attemptId", ownersAttempt)).andExpect(status().isNotFound());
        guard.resetRateLimit(mallory.id());
        postJson("/api/writing/sessions", mallory, Map.of("questionId", wq, "attemptId", malloryOther)).andExpect(status().isBadRequest());
        guard.resetRateLimit(mallory.id());
        postJson("/api/speaking/submissions", mallory, Map.of("questionId", sq, "attemptId", malloryOther)).andExpect(status().isBadRequest());
        assertEquals(0, count("select count(*) from writing_sessions where user_id = ?", mallory.id()));
        assertEquals(0, count("select count(*) from speaking_submissions where user_id = ?", mallory.id()));
    }

    /** Nói trong lượt ở khóa B (học viên có cả A và B): trừ lượt định kỳ của B. */
    @Test
    void speakingInAttemptChargesTheAttemptsCourse() throws Exception {
        var cms = editor();
        var a = course();
        var b = course();
        jdbc.update("update courses set ai_period = 'WEEK', ai_period_quota = 20 where id in (?, ?)", a.id(), b.id());
        long set = create(cms, Map.of("skill", "SPEAKING", "courseIds", List.of(a.id(), b.id())));
        long sq = question(set, "SPEAKING", 1, "Describe a trip.", "{\"part\":1,\"prompt\":\"Describe a trip.\"}", "{}");
        publish(cms, set);
        var u = student(5);
        enroll(u, a.id(), "ACTIVE");
        enroll(u, b.id(), "ACTIVE");
        long attempt = idOf(start(u, set, Map.of("courseId", b.id())).andExpect(status().isCreated()), "id");
        guard.resetRateLimit(u.id());
        long sub = idOf(postJson("/api/speaking/submissions", u, Map.of("questionId", sq, "attemptId", attempt)).andExpect(status().isCreated()), "submissionId");
        storage.put(jdbc.queryForObject("select object_key from speaking_submissions where id = ?", String.class, sub), wav(5));
        guard.resetRateLimit(u.id());
        postJson("/api/speaking/submissions/" + sub + "/complete", u, Map.of()).andExpect(status().isAccepted());
        assertEquals(1, count("select coalesce(sum(used), 0) from ai_period_usage where user_id = ? and course_id = ?", u.id(), b.id()));
        assertEquals(0, count("select coalesce(sum(used), 0) from ai_period_usage where user_id = ? and course_id = ?", u.id(), a.id()));
        assertEquals(5, balance(u));
    }

    /** Viết lại (chấm khi nộp lượt, SubmissionService) trong lượt ở khóa B: trừ lượt định kỳ của B. */
    @Test
    void rewriteGradingOnSubmitChargesTheAttemptsCourse() throws Exception {
        var cms = editor();
        var a = course();
        var b = course();
        jdbc.update("update courses set ai_period = 'WEEK', ai_period_quota = 20 where id in (?, ?)", a.id(), b.id());
        long set = create(cms, Map.of("skill", "GRAMMAR", "courseIds", List.of(a.id(), b.id())));
        long rq = question(set, "REWRITE", 1, "Viết lại bằng bị động",
                "{\"sentence\":\"People say exercise helps.\",\"requiredElement\":\"PASSIVE\"}", "{}");
        publish(cms, set);
        var u = student(5);
        enroll(u, a.id(), "ACTIVE");
        enroll(u, b.id(), "ACTIVE");
        long attempt = idOf(start(u, set, Map.of("courseId", b.id())).andExpect(status().isCreated()), "id");
        postJson("/api/attempts/" + attempt + "/submit", u, Map.of("answers", List.of(Map.of("questionId", rq, "answer", Map.of("text", "Exercise is said to help.")))))
                .andExpect(status().isOk());
        assertEquals(1, count("select count(*) from ai_jobs where attempt_id = ?", attempt));
        assertEquals(1, count("select coalesce(sum(used), 0) from ai_period_usage where user_id = ? and course_id = ?", u.id(), b.id()));
        assertEquals(0, count("select coalesce(sum(used), 0) from ai_period_usage where user_id = ? and course_id = ?", u.id(), a.id()));
        assertEquals(5, balance(u));
    }

    // ---- 2b. Bắt đầu lượt không courseId: backend tự chọn khóa ----

    private long attemptCourse(long attemptId) {
        return jdbc.queryForObject("select course_id from student_exercise_attempts where id = ?", Long.class, attemptId);
    }

    private long submitOnly(Account u, long attempt) throws Exception {
        postJson("/api/attempts/" + attempt + "/submit", u, Map.of("answers", List.of())).andExpect(status().isOk());
        return attempt;
    }

    @Test
    void restartWithoutCourseUsesLastAttemptsCourse() throws Exception {
        var cms = editor();
        var a = course();
        var b = course();
        long set = mcqSet(cms, Map.of("courseIds", List.of(a.id(), b.id())))[0];
        var u = student(0);
        enroll(u, a.id(), "ACTIVE");
        enroll(u, b.id(), "ACTIVE");
        submitOnly(u, idOf(start(u, set, Map.of("courseId", b.id())).andExpect(status().isCreated()), "id"));
        long again = idOf(start(u, set, Map.of()).andExpect(status().isCreated()), "id");
        assertEquals(b.id(), attemptCourse(again));
    }

    @Test
    void startWithoutCourseUsesTheOnlyUsableCourse() throws Exception {
        var cms = editor();
        var a = course();
        var b = course();
        long set = mcqSet(cms, Map.of("courseIds", List.of(a.id(), b.id())))[0];
        var u = student(0);
        enroll(u, a.id(), "ACTIVE");
        enroll(u, b.id(), "EXPIRED");
        long first = idOf(start(u, set, Map.of()).andExpect(status().isCreated()), "id");
        assertEquals(a.id(), attemptCourse(first));
    }

    @Test
    void startWithoutCourseAndSeveralUsableCoursesIs400() throws Exception {
        var cms = editor();
        var a = course();
        var b = course();
        long set = mcqSet(cms, Map.of("courseIds", List.of(a.id(), b.id())))[0];
        var u = student(0);
        enroll(u, a.id(), "ACTIVE");
        enroll(u, b.id(), "ACTIVE");
        start(u, set, Map.of()).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("practice_set_course_required"));
        // không quyền với khóa nào của đề: cổng bank chặn 403, không lộ thành 400
        var stranger = student(0);
        start(stranger, set, Map.of()).andExpect(status().isForbidden());
        assertEquals(0, count("select count(*) from student_exercise_attempts where user_id in (?, ?)", u.id(), stranger.id()));
    }

    @Test
    void restartWithoutCourseAfterLosingLastCourseFallsBackOrAsks() throws Exception {
        var cms = editor();
        var a = course();
        var b = course();
        var c = course();
        long set = mcqSet(cms, Map.of("courseIds", List.of(a.id(), b.id(), c.id())))[0];
        var u = student(0);
        enroll(u, a.id(), "ACTIVE");
        enroll(u, b.id(), "ACTIVE");
        submitOnly(u, idOf(start(u, set, Map.of("courseId", b.id())).andExpect(status().isCreated()), "id"));
        jdbc.update("update user_course_enrollments set status = 'EXPIRED' where user_id = ? and course_id = ?", u.id(), b.id());
        // mất quyền B, còn đúng A: dùng A, không dùng lại B
        long again = idOf(start(u, set, Map.of()).andExpect(status().isCreated()), "id");
        assertEquals(a.id(), attemptCourse(again));
        submitOnly(u, again);
        // lượt gần nhất là A; mất quyền A mà còn B, C (gia hạn B, mua C): không chắc khóa nào thì 400
        jdbc.update("update user_course_enrollments set status = 'EXPIRED' where user_id = ? and course_id = ?", u.id(), a.id());
        jdbc.update("update user_course_enrollments set status = 'ACTIVE' where user_id = ? and course_id = ?", u.id(), b.id());
        enroll(u, c.id(), "ACTIVE");
        start(u, set, Map.of()).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("practice_set_course_required"));
    }

    // ---- 2c. CMS danh sách phân trang CursorPage ----

    @Test
    void cmsListPagesByCursorAndValidatesLimitAndCursor() throws Exception {
        var cms = editor();
        var a = course();
        String tag = "pg" + UUID.randomUUID().toString().substring(0, 8);
        var made = new java.util.ArrayList<Long>();
        for (int i = 0; i < 21; i++) {
            made.add(create(cms, Map.of("title", tag + " đề " + i, "courseIds", List.of(a.id()))));
        }
        var first = json.readTree(call(HttpMethod.GET, CMS + "/practice-sets?q=" + tag, cms, null).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        assertEquals(20, first.get("data").size(), "limit mặc định 20");
        assertTrue(first.hasNonNull("nextCursor"));
        // đi hết bằng limit=5: đủ 21, không trùng, id giảm dần, trang cuối nextCursor null
        var seen = new java.util.ArrayList<Long>();
        String cursor = null;
        int pages = 0;
        do {
            var page = json.readTree(call(HttpMethod.GET, CMS + "/practice-sets?limit=5&q=" + tag + (cursor == null ? "" : "&cursor=" + cursor), cms, null)
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
            page.get("data").forEach(n -> seen.add(n.get("id").asLong()));
            cursor = page.hasNonNull("nextCursor") ? page.get("nextCursor").asText() : null;
            pages++;
        } while (cursor != null && pages < 10);
        assertEquals(5, pages);
        var expected = new java.util.ArrayList<>(made);
        expected.sort(java.util.Comparator.reverseOrder());
        assertEquals(expected, seen);
        // D-223: theo số trang, có tổng; '_' trong ô tìm là ký tự thường
        call(HttpMethod.GET, CMS + "/practice-sets?limit=20&page=2&q=" + tag, cms, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1)).andExpect(jsonPath("$.data[0].id").value(made.get(0)))
                .andExpect(jsonPath("$.total").value(21));
        call(HttpMethod.GET, CMS + "/practice-sets?page=1&status=PUBLISHED&q=" + tag, cms, null).andExpect(jsonPath("$.total").value(0));
        call(HttpMethod.GET, CMS + "/practice-sets?page=1&q=" + tag.replace("pg", "p_"), cms, null).andExpect(jsonPath("$.total").value(0));
        // limit lớn hơn 100: kẹp về 100 như các list CMS khác (Cursors.size)
        call(HttpMethod.GET, CMS + "/practice-sets?limit=100000&q=" + tag, cms, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(21)).andExpect(jsonPath("$.nextCursor").doesNotExist());
        for (String bad : List.of("limit=0", "limit=-1", "limit=abc", "cursor=%25%25%25", "cursor=YWJj" /* base64 "abc" */)) {
            call(HttpMethod.GET, CMS + "/practice-sets?" + bad, cms, null).andExpect(status().isBadRequest());
        }
        // cursor tự chế (id bất kỳ) chỉ là mốc id, không lộ gì ngoài danh sách editor vốn thấy; học viên không gọi được list CMS
        call(HttpMethod.GET, CMS + "/practice-sets?cursor=" + com.pps.smartenglish.shared.web.Cursors.encode(made.get(1)) + "&q=" + tag, cms, null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(1));
        call(HttpMethod.GET, CMS + "/practice-sets", student(0), null).andExpect(status().isForbidden());
    }

    // ---- 3. Phân quyền ----

    @Test
    void draftAndUnpublishedSetsAreHiddenFromEnrolledLearner() throws Exception {
        var cms = editor();
        var a = course();
        long draft = create(cms, Map.of("courseIds", List.of(a.id())));
        question(draft, "CHOICE_ONE", 1, "Chọn", "{}", "{}");
        long[] live = mcqSet(cms, Map.of("courseIds", List.of(a.id())));
        var u = student(0);
        enroll(u, a.id(), "ACTIVE");
        getJson("/api/banks/" + draft, u).andExpect(status().isNotFound());
        start(u, draft, Map.of("courseId", a.id())).andExpect(status().isNotFound());
        getJson("/api/banks/" + live[0], u).andExpect(status().isOk());

        call(HttpMethod.POST, CMS + "/banks/" + live[0] + "/unpublish", cms, null).andExpect(status().isOk());
        getJson("/api/banks/" + live[0], u).andExpect(status().isNotFound());
        start(u, live[0], Map.of("courseId", a.id())).andExpect(status().isNotFound());
        getJson("/api/me/courses/" + a.id() + "/practice-sets", u).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void startRejectsForgedExpiredOrUnlinkedCourse() throws Exception {
        var cms = editor();
        var a = course();
        var b = course();
        var own = course();
        long paid = mcqSet(cms, Map.of("courseIds", List.of(a.id(), b.id())))[0];
        long trial = mcqSet(cms, Map.of("courseIds", List.of(a.id()), "isTrial", true))[0];
        var u = student(0);
        enroll(u, a.id(), "EXPIRED");
        enroll(u, own.id(), "ACTIVE"); // khóa khác, không gắn đề
        getJson("/api/banks/" + paid, u).andExpect(status().isForbidden());
        start(u, paid, Map.of("courseId", a.id())).andExpect(status().isForbidden()); // hết hạn
        // không có quyền với đề: cổng bank chặn trước (403) dù courseId giả mạo
        start(u, paid, Map.of("courseId", own.id())).andExpect(status().isForbidden());
        start(u, paid, Map.of("courseId", 999_999_999L)).andExpect(status().isForbidden());
        start(u, paid, Map.of("courseId", "abc")).andExpect(status().isBadRequest());
        start(u, trial, Map.of("courseId", own.id())).andExpect(status().isBadRequest()); // học thử vẫn phải chọn khóa của đề
        start(u, trial, Map.of("courseId", 999_999_999L)).andExpect(status().isBadRequest());
        assertEquals(0, count("select count(*) from student_exercise_attempts where user_id = ?", u.id()));
    }

    @Test
    void cmsRejectsBadThumbnailForeignTopicAndIgnoresMassAssignment() throws Exception {
        var cms = editor();
        var a = course();
        var b = course();
        long audio = insert("media_assets", Map.of("kind", "AUDIO", "status", "READY", "storage_key", "k-" + UUID.randomUUID(), "uploaded_by", cms.id()));
        long pending = insert("media_assets", Map.of("kind", "IMAGE", "status", "PENDING", "storage_key", "k-" + UUID.randomUUID(), "uploaded_by", cms.id()));
        var base = new HashMap<String, Object>(Map.of("title", "Đề", "skill", "GRAMMAR", "courseIds", List.of(a.id())));
        for (long asset : new long[] {audio, pending}) {
            var bad = new HashMap<>(base);
            bad.put("thumbnailAssetId", asset);
            call(HttpMethod.POST, CMS + "/practice-sets", cms, bad).andExpect(status().isBadRequest());
        }
        long id = create(cms, Map.of("courseIds", List.of(a.id())));
        call(HttpMethod.PATCH, CMS + "/practice-sets/" + id, cms, Map.of("thumbnailAssetId", audio)).andExpect(status().isBadRequest());
        call(HttpMethod.PATCH, CMS + "/practice-sets/" + id, cms, Map.of("topicIds", List.of(b.topic()))).andExpect(status().isBadRequest());

        var mass = new HashMap<>(base);
        mass.putAll(Map.of("status", "PUBLISHED", "purpose", "COURSE", "topicId", a.topic(), "id", 1));
        long created = idOf(call(HttpMethod.POST, CMS + "/practice-sets", cms, mass).andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("DRAFT")), "id");
        var row = jdbc.queryForMap("select purpose, topic_id from question_banks where id = ?", created);
        assertEquals("PRACTICE_SET", row.get("purpose"));
        assertNull(row.get("topic_id"));

        long normal = bank(false); // bộ thường không sửa được qua endpoint đề luyện tập
        call(HttpMethod.GET, CMS + "/practice-sets/" + normal, cms, null).andExpect(status().isNotFound());
        call(HttpMethod.PATCH, CMS + "/practice-sets/" + normal, cms, Map.of("title", "x")).andExpect(status().isNotFound());
        call(HttpMethod.DELETE, CMS + "/practice-sets/" + normal, cms, null).andExpect(status().isNotFound());
    }

    // ---- 4. XP có, thống kê bài tập không ----

    @Test
    void submittingPracticeSetGrantsXpButLeavesExerciseStatsUnchanged() throws Exception {
        var cms = editor();
        var a = course();
        long[] s = mcqSet(cms, Map.of("courseIds", List.of(a.id()), "topicIds", List.of(a.topic())));
        var u = student(0);
        enroll(u, a.id(), "ACTIVE");
        String stats = getJson("/api/me/courses/" + a.id() + "/exercise-stats", u).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        long xpBefore = jdbc.queryForObject("select xp from user_profiles where user_id = ?", Long.class, u.id());

        long attempt = idOf(start(u, s[0], Map.of("courseId", a.id())).andExpect(status().isCreated()), "id");
        postJson("/api/attempts/" + attempt + "/submit", u, Map.of("answers", List.of(Map.of("questionId", s[1], "answer", Map.of("choiceId", s[2])))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.score").value(1));

        assertTrue(jdbc.queryForObject("select xp from user_profiles where user_id = ?", Long.class, u.id()) > xpBefore, "XP phải được cộng");
        getJson("/api/me/courses/" + a.id() + "/exercise-stats", u).andExpect(content().json(stats, true));
        getJson("/api/attempts/" + attempt, u).andExpect(status().isOk());
    }

    // ---- 5. Soạn bộ không topic: màn BankEditorPage, các dạng câu, nhóm, nhập hàng loạt ----

    @Test
    void editorWorksOnTopiclessSetAndLearnerCompletesIt() throws Exception {
        var cms = editor();
        var a = course();
        long id = create(cms, Map.of("courseIds", List.of(a.id())));
        call(HttpMethod.GET, CMS + "/banks/" + id, cms, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.bank.purpose").value("PRACTICE_SET"));
        var mcq = Map.of("type", "CHOICE_ONE", "prompt", "Chọn", "choices", List.of(Map.of("label", "A", "content", "a", "isCorrect", false),
                Map.of("label", "B", "content", "b", "isCorrect", true)));
        for (var q : List.of(mcq,
                Map.of("type", "WRITING", "prompt", "Viết", "payload", Map.of("task", "Do you agree?", "requiredWords", 120)),
                Map.of("type", "SPEAKING", "prompt", "Nói", "payload", Map.of("part", 1, "prompt", "Do you work or study?")))) {
            call(HttpMethod.POST, CMS + "/banks/" + id + "/questions", cms, q).andExpect(status().isCreated());
        }
        call(HttpMethod.POST, CMS + "/banks/" + id + "/groups", cms, Map.of("title", "Passage 1", "sortOrder", 1)).andExpect(status().isCreated());
        var preview = json.readTree(send(MockMvcRequestBuilders.multipart(CMS + "/banks/" + id + "/imports/preview")
                .param("text", "# Trắc nghiệm một đáp án\nQ: She was tired ___ she kept working.\nA) because\n*B) although\nC) so\n"), cms.accessToken())
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        var rows = new java.util.ArrayList<Map<String, Object>>();
        preview.get("rows").forEach(r -> {
            if (r.hasNonNull("question")) {
                rows.add(Map.of("line", r.get("line").asInt(), "question", json.convertValue(r.get("question"), Map.class)));
            }
        });
        call(HttpMethod.POST, CMS + "/banks/" + id + "/imports", cms, Map.of("source", "PASTE", "mode", "ALL_OR_NOTHING", "rows", rows))
                .andExpect(status().isCreated());
        assertEquals(4, count("select count(*) from questions where bank_id = ?", id));
        publish(cms, id);

        var u = student(0);
        enroll(u, a.id(), "ACTIVE");
        getJson("/api/banks/" + id, u).andExpect(status().isOk()).andExpect(jsonPath("$.questions.length()").value(4));
        long attempt = idOf(start(u, id, Map.of("courseId", a.id())).andExpect(status().isCreated()), "id");
        postJson("/api/attempts/" + attempt + "/submit", u, Map.of("answers", List.of())).andExpect(status().isOk());
        getJson("/api/attempts/" + attempt, u).andExpect(status().isOk());
    }
}
