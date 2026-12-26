package com.pps.smartenglish.exercise;

import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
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

/** FR-EX-07, D-187: đề luyện tập. CMS, danh sách và quyền của học viên, chọn khóa khi làm, trừ lượt AI đúng khóa, không tính tiến độ. */
class PracticeSetApiTest extends AiTestSupport {

    private static final String CMS = "/api/admin/cms";
    private static final String CHOICE_ONE = "CHOICE_ONE";

    private record Course(long id, long level, long topic, long topic2) {}

    private Course course() {
        long c = insert("courses", Map.of("slug", "ps-" + UUID.randomUUID(), "title", "Khóa " + UUID.randomUUID(), "status", "PUBLISHED"));
        long lv = insert("course_levels", Map.of("course_id", c, "code", "A", "title", "Level A", "status", "PUBLISHED"));
        long t1 = insert("topics", Map.of("level_id", lv, "title", "Unit 1", "sort_order", 1, "is_free_trial", false, "status", "PUBLISHED"));
        long t2 = insert("topics", Map.of("level_id", lv, "title", "Unit 2", "sort_order", 2, "is_free_trial", false, "status", "PUBLISHED"));
        return new Course(c, lv, t1, t2);
    }

    private Account withRole(String role) throws Exception {
        var u = register(newEmail(), PASSWORD);
        jdbc.update("insert into user_roles (user_id, role_id) select ?, id from roles where code = ?", u.id(), role);
        return login(u.email(), PASSWORD);
    }

    private ResultActions call(HttpMethod m, String url, Account a, Object body) throws Exception {
        var req = MockMvcRequestBuilders.request(m, url);
        if (body != null) {
            req.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
        }
        return a == null ? mvc.perform(req) : send(req, a.accessToken());
    }

    private static Map<String, Object> body(Object... kv) {
        var m = new HashMap<String, Object>();
        for (int i = 0; i < kv.length; i += 2) {
            m.put((String) kv[i], kv[i + 1]);
        }
        return m;
    }

    private long create(Account cms, Map<String, Object> extra) throws Exception {
        var b = body("title", "Đề " + UUID.randomUUID(), "skill", "GRAMMAR");
        b.putAll(extra);
        return idOf(call(HttpMethod.POST, CMS + "/practice-sets", cms, b).andExpect(status().isCreated()), "id");
    }

    private void publish(Account cms, long id) throws Exception {
        call(HttpMethod.POST, CMS + "/banks/" + id + "/publish", cms, null).andExpect(status().isOk());
    }

    /** Đề đã xuất bản (có một câu) gắn các khóa đã cho. */
    private long publishedSet(Account cms, Map<String, Object> extra) throws Exception {
        long id = create(cms, extra);
        question(id, CHOICE_ONE, 1, "Đề", "{}", "{}");
        publish(cms, id);
        return id;
    }

    private void enroll(Account u, long course, String status) {
        jdbc.update("insert into user_course_enrollments (user_id, course_id, status, starts_at, expires_at) values (?, ?, ?, ?, null)",
                u.id(), course, status, java.sql.Timestamp.from(java.time.Instant.parse("2020-01-01T00:00:00Z")));
    }

    private ResultActions list(Account u, long course, String query) throws Exception {
        return getJson("/api/me/courses/" + course + "/practice-sets" + query, u);
    }

    private ResultActions start(Account u, long bank, Object body) throws Exception {
        return postJson("/api/banks/" + bank + "/attempts", u, body);
    }

    // ---- CMS ----

    @Test
    void patchClearFlagsRemoveFieldsAndRejectValueWithFlag() throws Exception {
        var cms = withRole("EDITOR");
        var a = course();
        long id = create(cms, Map.of("description", "Mô tả", "level", "B1", "timeLimitSec", 600, "courseIds", List.of(a.id())));
        var url = CMS + "/practice-sets/" + id;
        for (var f : List.of(List.of("clearDescription", "description", "Mới"), List.of("clearLevel", "level", "B2"), List.of("clearTimeLimit", "timeLimitSec", 90))) {
            call(HttpMethod.PATCH, url, cms, Map.of(f.get(0), true, (String) f.get(1), f.get(2))).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.error.details." + f.get(1)).exists());
        }
        call(HttpMethod.PATCH, url, cms, Map.of("clearDescription", true)).andExpect(status().isOk()).andExpect(jsonPath("$.description").doesNotExist())
                .andExpect(jsonPath("$.level").value("B1")).andExpect(jsonPath("$.timeLimitSec").value(600));
        call(HttpMethod.PATCH, url, cms, Map.of("clearLevel", true)).andExpect(status().isOk()).andExpect(jsonPath("$.level").doesNotExist())
                .andExpect(jsonPath("$.timeLimitSec").value(600));
        call(HttpMethod.PATCH, url, cms, Map.of("clearTimeLimit", true)).andExpect(status().isOk()).andExpect(jsonPath("$.timeLimitSec").doesNotExist());
    }

    @Test
    void cmsCreatePatchPublishListAndDelete() throws Exception {
        var cms = withRole("EDITOR");
        var a = course();
        var b = course();
        long asset = insert("media_assets", Map.of("kind", "IMAGE", "status", "READY", "storage_key", "k-" + UUID.randomUUID(),
                "uploaded_by", cms.id(), "width", 10, "height", 10));
        long id = create(cms, Map.of("description", "Mô tả", "level", "B1", "courseIds", List.of(a.id()), "topicIds", List.of(a.topic()),
                "thumbnailAssetId", asset, "isTrial", true));
        call(HttpMethod.GET, CMS + "/practice-sets/" + id, cms, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DRAFT")).andExpect(jsonPath("$.skill").value("GRAMMAR"))
                .andExpect(jsonPath("$.mode").value("PRACTICE")).andExpect(jsonPath("$.isTrial").value(true))
                .andExpect(jsonPath("$.thumbnailUrl").isNotEmpty()).andExpect(jsonPath("$.courses[0].id").value(a.id()))
                .andExpect(jsonPath("$.topics[0].id").value(a.topic())).andExpect(jsonPath("$.topics[0].levelTitle").value("Level A"));

        // đổi khóa mà topic cũ không thuộc khóa mới
        call(HttpMethod.PATCH, CMS + "/practice-sets/" + id, cms, Map.of("courseIds", List.of(b.id()))).andExpect(status().isBadRequest());
        call(HttpMethod.PATCH, CMS + "/practice-sets/" + id, cms, Map.of("courseIds", List.of(b.id()), "topicIds", List.of(b.topic()), "skill", "reading", "clearThumbnail", true))
                .andExpect(status().isOk()).andExpect(jsonPath("$.skill").value("READING")).andExpect(jsonPath("$.thumbnailUrl").doesNotExist())
                .andExpect(jsonPath("$.courses[0].id").value(b.id()));

        call(HttpMethod.POST, CMS + "/banks/" + id + "/publish", cms, null).andExpect(status().isBadRequest()); // chưa có câu
        question(id, CHOICE_ONE, 1, "Đề", "{}", "{}");
        publish(cms, id);
        call(HttpMethod.GET, CMS + "/practice-sets?status=PUBLISHED&skill=READING&courseId=" + b.id() + "&q=" + "Đề".toLowerCase(), cms, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].id").value(id)).andExpect(jsonPath("$.data[0].questionCount").value(1))
                .andExpect(jsonPath("$.data[0].courseCount").value(1)).andExpect(jsonPath("$.data[0].topicCount").value(1))
                .andExpect(jsonPath("$.nextCursor").doesNotExist());
        call(HttpMethod.GET, CMS + "/practice-sets?status=DRAFT&courseId=" + b.id(), cms, null).andExpect(jsonPath("$.data.length()").value(0));
        call(HttpMethod.DELETE, CMS + "/practice-sets/" + id, cms, null).andExpect(status().isConflict()); // đang xuất bản

        long empty = create(cms, Map.of("courseIds", List.of(a.id())));
        call(HttpMethod.DELETE, CMS + "/practice-sets/" + empty, cms, null).andExpect(status().isNoContent());
        call(HttpMethod.GET, CMS + "/practice-sets/" + empty, cms, null).andExpect(status().isNotFound());
    }

    @Test
    void cmsValidation() throws Exception {
        var cms = withRole("EDITOR");
        var a = course();
        var b = course();
        var base = body("title", "Đề", "skill", "GRAMMAR", "courseIds", List.of(a.id()));
        call(HttpMethod.POST, CMS + "/practice-sets", cms, with(base, "topicIds", List.of(b.topic()))).andExpect(status().isBadRequest());
        call(HttpMethod.POST, CMS + "/practice-sets", cms, with(base, "courseIds", List.of())).andExpect(status().isBadRequest());
        call(HttpMethod.POST, CMS + "/practice-sets", cms, with(base, "courseIds", List.of(999_999L))).andExpect(status().isBadRequest());
        call(HttpMethod.POST, CMS + "/practice-sets", cms, with(base, "skill", "DANCING")).andExpect(status().isBadRequest());
        call(HttpMethod.POST, CMS + "/practice-sets", cms, with(base, "level", "Z9")).andExpect(status().isBadRequest());
        call(HttpMethod.POST, CMS + "/practice-sets", cms, with(base, "title", "x".repeat(201))).andExpect(status().isBadRequest());
        call(HttpMethod.POST, CMS + "/practice-sets", cms, with(base, "description", "x".repeat(501))).andExpect(status().isBadRequest());
        call(HttpMethod.POST, CMS + "/practice-sets", cms, with(base, "thumbnailAssetId", 999_999L)).andExpect(status().isBadRequest());

        long id = create(cms, Map.of("courseIds", List.of(a.id())));
        long lesson = insert("lessons", Map.of("topic_id", a.topic(), "type", "VOCABULARY", "title", "B", "status", "PUBLISHED",
                "video_source", "YOUTUBE", "video_ref", "dQw4w9WgXcQ", "duration_sec", 60));
        call(HttpMethod.PATCH, CMS + "/banks/" + id, cms, Map.of("lessonId", lesson)).andExpect(status().isBadRequest());
        call(HttpMethod.POST, CMS + "/banks/" + id + "/questions", cms, Map.of("type", "GAP_FILL", "variant", "SHORT", "prompt", "x", "payload", Map.of("gaps", List.of(Map.of("id", "1", "mode", "TYPE"))),
                "answerKey", Map.of("gaps", Map.of("1", Map.of("accepted", List.of("x")))))).andExpect(status().isBadRequest());
        call(HttpMethod.POST, CMS + "/banks/" + id + "/questions", cms, Map.of("type", CHOICE_ONE, "prompt", "Chọn", "payload", Map.of(),
                "choices", List.of(Map.of("label", "A", "content", "a", "isCorrect", true), Map.of("label", "B", "content", "b", "isCorrect", false))))
                .andExpect(status().isCreated());
    }

    private static Map<String, Object> with(Map<String, Object> base, String k, Object v) {
        var m = new HashMap<>(base);
        m.put(k, v);
        return m;
    }

    @Test
    void cmsRequiresContentPermission() throws Exception {
        var a = course();
        long id = create(withRole("EDITOR"), Map.of("courseIds", List.of(a.id())));
        for (Account u : new Account[] {student(0), withRole("ASSISTANT")}) {
            call(HttpMethod.GET, CMS + "/practice-sets", u, null).andExpect(status().isForbidden());
            call(HttpMethod.POST, CMS + "/practice-sets", u, body("title", "x", "skill", "GRAMMAR", "courseIds", List.of(a.id()))).andExpect(status().isForbidden());
            call(HttpMethod.PATCH, CMS + "/practice-sets/" + id, u, Map.of("title", "y")).andExpect(status().isForbidden());
            call(HttpMethod.DELETE, CMS + "/practice-sets/" + id, u, null).andExpect(status().isForbidden());
        }
        call(HttpMethod.GET, CMS + "/practice-sets", null, null).andExpect(status().isUnauthorized());
    }

    // ---- Học viên ----

    @Test
    void learnerListsPublishedSetsOfTheCourseWithFilters() throws Exception {
        var cms = withRole("EDITOR");
        var a = course();
        var other = course();
        long g1 = publishedSet(cms, Map.of("skill", "GRAMMAR", "courseIds", List.of(a.id()), "topicIds", List.of(a.topic())));
        long r2 = publishedSet(cms, Map.of("skill", "READING", "courseIds", List.of(a.id(), other.id()), "topicIds", List.of(a.topic2())));
        long free = publishedSet(cms, Map.of("skill", "READING", "courseIds", List.of(a.id())));
        create(cms, Map.of("courseIds", List.of(a.id()))); // bản nháp
        publishedSet(cms, Map.of("courseIds", List.of(other.id()))); // khóa khác
        var u = student(0);
        enroll(u, a.id(), "ACTIVE");
        start(u, g1, Map.of("courseId", a.id())).andExpect(status().isCreated());

        list(u, a.id(), "").andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[?(@.id==" + g1 + ")].locked").value(false))
                .andExpect(jsonPath("$[?(@.id==" + g1 + ")].my.attempts").value(0))
                .andExpect(jsonPath("$[?(@.id==" + g1 + ")].my.openAttemptId").isNotEmpty())
                .andExpect(jsonPath("$[?(@.id==" + g1 + ")].topics[0].title").value("Unit 1"))
                .andExpect(jsonPath("$[?(@.id==" + g1 + ")].questionCount").value(1));
        list(u, a.id(), "?skill=reading").andExpect(jsonPath("$[*].id", hasItems((int) r2, (int) free))).andExpect(jsonPath("$[?(@.id==" + g1 + ")]").isEmpty());
        // topicId: đề có topic đó hoặc không gắn topic nào
        list(u, a.id(), "?topicId=" + a.topic()).andExpect(jsonPath("$[*].id", hasItems((int) g1, (int) free)))
                .andExpect(jsonPath("$[?(@.id==" + r2 + ")]").isEmpty());
    }

    @Test
    void learnerListLockedAndAccessRules() throws Exception {
        var cms = withRole("EDITOR");
        var a = course();
        long paid = publishedSet(cms, Map.of("courseIds", List.of(a.id())));
        long trial = publishedSet(cms, Map.of("courseIds", List.of(a.id()), "isTrial", true));
        long trialExam = publishedSet(cms, Map.of("courseIds", List.of(a.id()), "isTrial", true, "mode", "EXAM"));

        var expired = student(0);
        enroll(expired, a.id(), "EXPIRED");
        list(expired, a.id(), "").andExpect(status().isOk()).andExpect(jsonPath("$[?(@.id==" + paid + ")].locked").value(true))
                .andExpect(jsonPath("$[?(@.id==" + trial + ")].locked").value(false))
                .andExpect(jsonPath("$[?(@.id==" + trialExam + ")].locked").value(true));
        var stranger = student(0);
        list(stranger, a.id(), "").andExpect(status().isForbidden());
        list(stranger, 999_999, "").andExpect(status().isNotFound());
    }

    @Test
    void startRequiresAnOwnedCourseOfTheSet() throws Exception {
        var cms = withRole("EDITOR");
        var a = course();
        var b = course();
        var c = course();
        long paid = publishedSet(cms, Map.of("courseIds", List.of(a.id(), b.id())));
        long trial = publishedSet(cms, Map.of("courseIds", List.of(a.id()), "isTrial", true));
        long trialExam = publishedSet(cms, Map.of("courseIds", List.of(a.id()), "isTrial", true, "mode", "EXAM"));

        var bought = student(0);
        enroll(bought, a.id(), "ACTIVE");
        var both = student(0);
        enroll(both, a.id(), "ACTIVE");
        enroll(both, b.id(), "ACTIVE");
        start(both, paid, Map.of()).andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.code").value("practice_set_course_required")); // thiếu courseId, hai khóa đều còn quyền: không đoán được
        start(bought, paid, Map.of("courseId", c.id())).andExpect(status().isBadRequest()); // khóa không thuộc đề
        start(bought, paid, Map.of("courseId", b.id())).andExpect(status().isForbidden()); // thuộc đề nhưng chưa mua khóa đó
        long attempt = idOf(start(bought, paid, Map.of()).andExpect(status().isCreated()), "id"); // thiếu courseId, chỉ một khóa còn quyền: tự chọn
        assertEquals(a.id(), jdbc.queryForObject("select course_id from student_exercise_attempts where id = ?", Long.class, attempt));
        getJson("/api/banks/" + paid, bought).andExpect(status().isOk());
        start(bought, paid, Map.of("courseId", a.id())).andExpect(status().isConflict()); // D-147: một lượt mở

        var stranger = student(0);
        start(stranger, paid, Map.of("courseId", a.id())).andExpect(status().isForbidden());
        getJson("/api/banks/" + paid, stranger).andExpect(status().isForbidden());
        start(stranger, trial, Map.of("courseId", a.id())).andExpect(status().isCreated()); // học thử
        start(stranger, trialExam, Map.of("courseId", a.id())).andExpect(status().isForbidden()); // D-35

        // bộ thường bỏ qua courseId
        long normal = bank(true);
        long plain = idOf(start(stranger, normal, Map.of("courseId", a.id())).andExpect(status().isCreated()), "id");
        assertEquals(0, count("select count(*) from student_exercise_attempts where id = ? and course_id is not null", plain));
    }

    @Test
    void startNeedsLearnAccess() throws Exception {
        var cms = withRole("EDITOR");
        var a = course();
        long set = publishedSet(cms, Map.of("courseIds", List.of(a.id())));
        var u = student(0);
        enroll(u, a.id(), "ACTIVE");
        var admin = withRole("ADMIN");
        call(HttpMethod.PUT, "/api/admin/users/" + u.id() + "/permissions/learn.access", admin, Map.of("effect", "REVOKE")).andExpect(status().isOk());
        start(u, set, Map.of("courseId", a.id())).andExpect(status().isForbidden());
        list(u, a.id(), "").andExpect(status().isForbidden());
    }

    @Test
    void writingChargesTheCourseChosenForTheAttempt() throws Exception {
        var cms = withRole("EDITOR");
        var a = course();
        var b = course();
        jdbc.update("update courses set ai_period = 'WEEK', ai_period_quota = 20 where id in (?, ?)", a.id(), b.id());
        long set = create(cms, Map.of("skill", "WRITING", "courseIds", List.of(a.id(), b.id())));
        long wq = writingQuestion(set);
        publish(cms, set);
        var u = student(5);
        enroll(u, a.id(), "ACTIVE");
        enroll(u, b.id(), "ACTIVE");
        long attempt = idOf(start(u, set, Map.of("courseId", b.id())).andExpect(status().isCreated()), "id");
        guard.resetRateLimit(u.id());
        long session = idOf(postJson("/api/writing/sessions", u, Map.of("questionId", wq, "attemptId", attempt)).andExpect(status().isCreated()), "sessionId");
        postJson("/api/writing/sessions/" + session + "/submit", u, Map.of("finalText", "I agree with online learning because it is flexible."),
                UUID.randomUUID().toString()).andExpect(status().isAccepted());
        assertEquals(1, count("select used from ai_period_usage where user_id = ? and course_id = ?", u.id(), b.id()));
        assertEquals(0, count("select count(*) from ai_period_usage where user_id = ? and course_id = ?", u.id(), a.id()));
        assertEquals(5, balance(u)); // pool nguyên vẹn
    }

    @Test
    void practiceSetDoesNotChangeTopicProgress() throws Exception {
        var cms = withRole("EDITOR");
        var a = course();
        long set = publishedSet(cms, Map.of("courseIds", List.of(a.id()), "topicIds", List.of(a.topic())));
        var u = student(0);
        enroll(u, a.id(), "ACTIVE");
        String before = getJson("/api/me/courses/" + a.id() + "/progress", u).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        long attempt = idOf(start(u, set, Map.of("courseId", a.id())), "id");
        postJson("/api/attempts/" + attempt + "/submit", u, Map.of("answers", List.of())).andExpect(status().isOk());
        getJson("/api/me/courses/" + a.id() + "/progress", u).andExpect(content().json(before, true));
        list(u, a.id(), "").andExpect(jsonPath("$[0].my.attempts").value(1)).andExpect(jsonPath("$[0].my.openAttemptId").doesNotExist());
    }
}
