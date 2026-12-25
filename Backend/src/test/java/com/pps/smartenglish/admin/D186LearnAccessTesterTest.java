package com.pps.smartenglish.admin;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasItem;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pps.smartenglish.classroom.service.ClassService;
import com.pps.smartenglish.support.ApiTestBase;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.SimpleJdbcInsert;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** Tester đợt D-186 / D-185 / #110: khu Học viên theo learn.access ở điểm ghép với lớp học, CMS và Luyện thêm. */
class D186LearnAccessTesterTest extends ApiTestBase {

    private static final String PASSWORD = "Password123!";

    private long insert(String table, Map<String, Object> cols) {
        return new SimpleJdbcInsert(jdbc).withTableName(table).usingGeneratedKeyColumns("id")
                .usingColumns(cols.keySet().toArray(String[]::new)).executeAndReturnKey(cols).longValue();
    }

    private ResultActions call(HttpMethod method, String url, Account a, Object body) throws Exception {
        var req = MockMvcRequestBuilders.request(method, url);
        if (body != null) {
            req.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
        }
        return send(req, a.accessToken());
    }

    private Account onlyRole(String role) throws Exception {
        var u = register(newEmail(), PASSWORD);
        jdbc.update("delete from user_roles where user_id = ?", u.id());
        jdbc.update("insert into user_roles (user_id, role_id) select ?, id from roles where code = ?", u.id(), role);
        return login(u.email(), PASSWORD);
    }

    private Account admin() throws Exception {
        return onlyRole("ADMIN");
    }

    private void override(Account admin, long userId, String perm, String effect) throws Exception {
        call(HttpMethod.PUT, "/api/admin/users/" + userId + "/permissions/" + perm, admin, Map.of("effect", effect))
                .andExpect(status().isOk());
    }

    /** Lớp đang chạy có một giáo viên, một học viên ACTIVE và một bài giao trên bộ PUBLISHED. */
    private record Cls(long course, long classId, long assignment, Account teacher, Account student) {}

    private Cls classWithAssignment() throws Exception {
        long c = insert("courses", Map.of("slug", "d186-" + UUID.randomUUID(), "title", "Khóa", "status", "PUBLISHED",
                "delivery_mode", "CLASS_BASED"));
        long lv = insert("course_levels", Map.of("course_id", c, "code", "A", "title", "Level A", "status", "PUBLISHED", "sort_order", 0));
        long t = insert("topics", Map.of("level_id", lv, "title", "Unit A", "is_free_trial", false, "status", "PUBLISHED", "sort_order", 0));
        long bank = insert("question_banks", Map.of("topic_id", t, "title", "Bộ", "is_trial", false, "status", "PUBLISHED", "mode", "PRACTICE"));
        insert("questions", Map.of("bank_id", bank, "type", "CHOICE_ONE", "prompt", "Câu"));
        long cls = insert("classes", Map.of("course_id", c, "name", "Lớp " + UUID.randomUUID().toString().substring(0, 4),
                "starts_on", LocalDate.now(ClassService.VN).minusDays(10), "ends_on", LocalDate.now(ClassService.VN).plusDays(60),
                "mode", "ONLINE", "capacity", 20));
        var teacher = onlyRole("ASSISTANT");
        jdbc.update("insert into class_staff (class_id, user_id, role, assigned_from) values (?, ?, 'TEACHER', ?)", cls, teacher.id(),
                LocalDate.now(ClassService.VN).minusDays(10));
        var s = register(newEmail(), PASSWORD);
        jdbc.update("insert into user_course_enrollments (user_id, course_id, status, starts_at, expires_at) values (?, ?, 'ACTIVE', "
                + "TIMESTAMP '2020-01-01 00:00:00', TIMESTAMP '2099-01-01 00:00:00')", s.id(), c);
        jdbc.update("insert into class_members (class_id, course_id, user_id, status, live_key, joined_at) values (?, ?, ?, 'ACTIVE', ?, CURRENT_TIMESTAMP)",
                cls, c, s.id(), c + ":" + s.id());
        String res = call(HttpMethod.POST, "/api/classes/" + cls + "/assignments", teacher,
                Map.of("bankId", bank, "dueAt", Instant.now().plus(48, ChronoUnit.HOURS).toString()))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return new Cls(c, cls, json.readTree(res).get("id").asLong(), teacher, s);
    }

    // D-186: "làm bài" thuộc khu Học viên. Bắt đầu bài giao tạo lượt làm bài nên phải cần learn.access.
    @Test
    void studentWithLearnAccessRevokedCannotStartAssignedWork() throws Exception {
        var f = classWithAssignment();
        override(admin(), f.student().id(), "learn.access", "REVOKE");
        int before = count("select count(*) from student_exercise_attempts where user_id = ?", f.student().id());

        call(HttpMethod.POST, "/api/classes/" + f.classId() + "/assignments/" + f.assignment() + "/start", f.student(), null)
                .andExpect(status().isForbidden());

        assertEquals(before, count("select count(*) from student_exercise_attempts where user_id = ?", f.student().id()));
    }

    @Test
    void studentWithLearnAccessRevokedCannotReadOwnAssignmentWork() throws Exception {
        var f = classWithAssignment();
        override(admin(), f.student().id(), "learn.access", "REVOKE");
        call(HttpMethod.GET, "/api/classes/" + f.classId() + "/assignments/" + f.assignment() + "/mine", f.student(), null)
                .andExpect(status().isForbidden());
        call(HttpMethod.GET, "/api/me/assignments", f.student(), null).andExpect(status().isForbidden());
    }

    // Giáo viên không có learn.access vẫn giao, theo dõi bài của lớp mình (khu Giảng dạy không bị chặn nhầm).
    @Test
    void teacherWithoutLearnAccessStillWorksOnOwnClass() throws Exception {
        var f = classWithAssignment();
        call(HttpMethod.GET, "/api/me/courses", f.teacher(), null).andExpect(status().isForbidden());
        call(HttpMethod.GET, "/api/classes/" + f.classId() + "/assignments", f.teacher(), null).andExpect(status().isOk());
        call(HttpMethod.GET, "/api/classes/" + f.classId() + "/assignments/" + f.assignment() + "/progress", f.teacher(), null)
                .andExpect(status().isOk());
        call(HttpMethod.GET, "/api/classes/" + f.classId() + "/sessions", f.teacher(), null).andExpect(status().isOk());
        call(HttpMethod.GET, "/api/teaching/classes", f.teacher(), null).andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", hasItem((int) f.classId())));
        call(HttpMethod.GET, "/api/grammar-elements", f.teacher(), null).andExpect(status().isOk());
    }

    // ClassAccess đòi class.teach: thu hồi thì mất quyền theo lớp ngay, kể cả khi còn trong class_staff.
    @Test
    void revokingClassTeachCutsClassAccessImmediately() throws Exception {
        var f = classWithAssignment();
        override(admin(), f.teacher().id(), "class.teach", "REVOKE");
        call(HttpMethod.GET, "/api/classes/" + f.classId() + "/sessions", f.teacher(), null).andExpect(status().isNotFound());
        call(HttpMethod.GET, "/api/classes/" + f.classId() + "/assignments", f.teacher(), null).andExpect(status().isNotFound());
        call(HttpMethod.GET, "/api/classes/" + f.classId(), f.teacher(), null).andExpect(status().isNotFound());
        call(HttpMethod.GET, "/api/teaching/classes", f.teacher(), null).andExpect(status().isForbidden());
    }

    // Override GRANT/REVOKE learn.access có hiệu lực ngay với token đang dùng.
    @Test
    void grantAndRevokeLearnAccessTakeEffectWithSameToken() throws Exception {
        var teacher = onlyRole("ASSISTANT");
        var admin = admin();
        call(HttpMethod.GET, "/api/me/orders", teacher, null).andExpect(status().isForbidden());
        override(admin, teacher.id(), "learn.access", "GRANT");
        call(HttpMethod.GET, "/api/me/orders", teacher, null).andExpect(status().isOk());
        call(HttpMethod.GET, "/api/me/permissions", teacher, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.permissions", hasItem("learn.access")));
        override(admin, teacher.id(), "learn.access", "REVOKE");
        call(HttpMethod.GET, "/api/me/orders", teacher, null).andExpect(status().isForbidden());
    }

    // Lỗi 403 của interceptor dùng chung envelope, không lộ tên lớp/stack.
    @Test
    void learnerZoneDenialUsesStandardEnvelope() throws Exception {
        var teacher = onlyRole("ASSISTANT");
        call(HttpMethod.GET, "/api/me/courses", teacher, null).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("forbidden"))
                .andExpect(jsonPath("$.trace").doesNotExist());
    }

    // Không token: khu Học viên vẫn 401 (không phải 403) vì Spring Security chặn trước interceptor.
    @Test
    void anonymousGets401OnLearnerApi() throws Exception {
        mvc.perform(MockMvcRequestBuilders.get("/api/me/courses")).andExpect(status().isUnauthorized());
        mvc.perform(MockMvcRequestBuilders.get("/api/me/orders")).andExpect(status().isUnauthorized());
    }

    // Mục 5: Luyện thêm chỉ nhận REVIEW | CHALLENGE; SKILL (bản thử D-187 đã gỡ) phải 400.
    @Test
    void extraPracticeRejectsSkillScope() throws Exception {
        var s = register(newEmail(), PASSWORD);
        long c = insert("courses", Map.of("slug", "d187-" + UUID.randomUUID(), "title", "Khóa", "status", "PUBLISHED"));
        for (String scope : new String[] {"SKILL", "skill", ""}) {
            call(HttpMethod.POST, "/api/me/courses/" + c + "/extra-practice/attempts", s, Map.of("scope", scope, "kind", "AUTO"))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.details.scope").exists());
        }
    }

    // D-185: cây CMS kèm bộ của từng bài giảng (kể cả nháp), không lẫn bộ của bài khác hay bộ không gắn bài.
    @Test
    void cmsTreeListsBanksUnderTheirLessonOnly() throws Exception {
        var editor = onlyRole("EDITOR");
        long c = insert("courses", Map.of("slug", "d185-" + UUID.randomUUID(), "title", "Khóa", "status", "DRAFT"));
        long lv = insert("course_levels", Map.of("course_id", c, "code", "A", "title", "L", "status", "DRAFT"));
        long t = insert("topics", Map.of("level_id", lv, "title", "T", "status", "DRAFT"));
        long l1 = insert("lessons", Map.of("topic_id", t, "type", "THEORY", "title", "B1", "status", "DRAFT"));
        long l2 = insert("lessons", Map.of("topic_id", t, "type", "GRAMMAR", "title", "B2", "status", "DRAFT"));
        long b1 = insert("question_banks", Map.of("topic_id", t, "lesson_id", l1, "title", "Nháp", "status", "DRAFT", "mode", "PRACTICE"));
        long b2 = insert("question_banks", Map.of("topic_id", t, "lesson_id", l1, "title", "Đã xuất bản", "status", "PUBLISHED", "mode", "EXAM"));
        insert("question_banks", Map.of("topic_id", t, "title", "Không gắn bài", "status", "DRAFT", "mode", "PRACTICE"));

        String body = call(HttpMethod.GET, "/api/admin/cms/courses/" + c, editor, null).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        var tree = json.readTree(body);
        var lessons = tree.at("/levels/0/topics/0/lessons");
        var byId = new java.util.HashMap<Long, com.fasterxml.jackson.databind.JsonNode>();
        lessons.forEach(n -> byId.put(n.get("id").asLong(), n));
        var ids = new java.util.ArrayList<Long>();
        byId.get(l1).get("banks").forEach(b -> ids.add(b.get("id").asLong()));
        org.hamcrest.MatcherAssert.assertThat(ids, containsInAnyOrder(b1, b2));
        assertEquals(0, byId.get(l2).get("banks").size());

        // học viên và giáo viên không đọc được cây CMS
        call(HttpMethod.GET, "/api/admin/cms/courses/" + c, register(newEmail(), PASSWORD), null).andExpect(status().isForbidden());
        call(HttpMethod.GET, "/api/admin/cms/courses/" + c, onlyRole("ASSISTANT"), null).andExpect(status().isForbidden());
    }

    // D-185: không gắn được bộ vào bài giảng của topic khác; đề đầu vào không nhận clearLesson; người không có cms.content bị 403.
    @Test
    void bankLessonLinkGuards() throws Exception {
        var editor = onlyRole("EDITOR");
        long c = insert("courses", Map.of("slug", "d185b-" + UUID.randomUUID(), "title", "Khóa", "status", "DRAFT"));
        long lv = insert("course_levels", Map.of("course_id", c, "code", "A", "title", "L", "status", "DRAFT"));
        long t1 = insert("topics", Map.of("level_id", lv, "title", "T1", "status", "DRAFT"));
        long t2 = insert("topics", Map.of("level_id", lv, "title", "T2", "status", "DRAFT"));
        long foreign = insert("lessons", Map.of("topic_id", t2, "type", "SKILLS", "title", "Bài T2", "status", "DRAFT"));
        long bank = insert("question_banks", Map.of("topic_id", t1, "title", "Bộ", "status", "DRAFT", "mode", "PRACTICE"));

        call(HttpMethod.PATCH, "/api/admin/cms/banks/" + bank, editor, Map.of("lessonId", foreign)).andExpect(status().isBadRequest());
        call(HttpMethod.PATCH, "/api/admin/cms/banks/" + bank, editor, Map.of("lessonId", 999_999_999L)).andExpect(status().isBadRequest());
        assertEquals(0, count("select count(*) from question_banks where id = ? and lesson_id is not null", bank));
        call(HttpMethod.GET, "/api/admin/cms/banks/" + bank, editor, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.topicLessons").isEmpty());

        long placement = jdbc.queryForObject("insert into question_banks (title, status, mode, purpose, is_trial, time_limit_sec) "
                + "values ('Đầu vào', 'DRAFT', 'EXAM', 'PLACEMENT', false, 600) returning id", Long.class);
        call(HttpMethod.PATCH, "/api/admin/cms/banks/" + placement, editor, Map.of("clearLesson", true)).andExpect(status().isBadRequest());

        call(HttpMethod.PATCH, "/api/admin/cms/banks/" + bank, onlyRole("ASSISTANT"), Map.of("clearLesson", true))
                .andExpect(status().isForbidden());
        call(HttpMethod.PATCH, "/api/admin/cms/banks/" + bank, register(newEmail(), PASSWORD), Map.of("clearLesson", true))
                .andExpect(status().isForbidden());
    }
}
