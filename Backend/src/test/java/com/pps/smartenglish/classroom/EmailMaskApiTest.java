package com.pps.smartenglish.classroom;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pps.smartenglish.shared.web.EmailMask;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;

/** D-250: danh sách chỉ trả email đã che, trang chi tiết trả đủ, giáo viên và trợ giảng không bao giờ thấy đủ. */
class EmailMaskApiTest extends ClassTestBase {

    private final List<String> addedRoles = new ArrayList<>();

    private String get(Account by, String url) throws Exception {
        return ok(HttpMethod.GET, by, url, null);
    }

    private String ok(HttpMethod method, Account by, String url, Object body) throws Exception {
        return call(method, url, by.accessToken(), body).andExpect(status().is2xxSuccessful()).andReturn().getResponse().getContentAsString();
    }

    private static void masked(String body, Account s) {
        assertThat(body).contains(EmailMask.mask(s.email())).doesNotContain(s.email());
    }

    private Account buyer(long courseId) throws Exception {
        var s = register(newEmail(), PASSWORD);
        jdbc.update("insert into user_course_enrollments (user_id, course_id, status, starts_at) values (?, ?, 'ACTIVE', CURRENT_TIMESTAMP)",
                s.id(), courseId);
        return s;
    }

    @Test
    void accountListIsMaskedAndEditingNameKeepsRealEmail() throws Exception {
        var admin = withRole("ADMIN");
        var s = register(newEmail(), PASSWORD);
        String url = "/api/admin/users/" + s.id() + "/account";

        masked(get(admin, "/api/admin/accounts?q=" + s.email()), s);
        assertThat(get(admin, url)).contains(s.email());
        call(HttpMethod.GET, url, withRole("SUPPORT").accessToken(), null).andExpect(status().isForbidden());

        ok(HttpMethod.PATCH, admin, url, Map.of("displayName", "Tên Mới", "reason", "x"));
        call(HttpMethod.PATCH, url, admin.accessToken(), Map.of("email", EmailMask.mask(s.email()), "reason", "x"))
                .andExpect(status().isBadRequest());
        assertThat(jdbc.queryForObject("select email from users where id = ?", String.class, s.id())).isEqualTo(s.email());
    }

    @Test
    void studentSearchIsMaskedAndDetailIsFullExceptForTeachingStaff() throws Exception {
        var s = register(newEmail(), PASSWORD);
        var support = withRole("SUPPORT");
        String detail = "/api/admin/support/students/" + s.id();

        masked(get(support, "/api/admin/support/students?q=" + s.email()), s);
        assertThat(get(support, detail)).contains(s.email());
        assertThat(get(withRole("TRAINING_MANAGER"), detail)).contains(s.email());
        for (String role : List.of("TEACHER", "ASSISTANT")) {
            var staff = withRole(role);
            masked(get(staff, detail), s);
            masked(get(staff, "/api/admin/support/students?q=" + s.email()), s);
        }
    }

    @Test
    void teacherNeedsTheWholeAddressToSearchByEmail() throws Exception {
        var s = register(newEmail(), PASSWORD);
        String part = s.email().substring(s.email().indexOf('@') - 3); // có '@' nên không thể khớp tên đăng nhập
        String url = "/api/admin/support/students?q=";
        assertThat(get(withRole("SUPPORT"), url + part)).contains(EmailMask.mask(s.email()));
        assertThat(json.readTree(get(withRole("TEACHER"), url + part))).isEmpty();
    }

    @Test
    void anotherRoleOnlyUnmasksWhenItGrantsStudentView() throws Exception {
        var s = register(newEmail(), PASSWORD);
        String detail = "/api/admin/support/students/" + s.id();
        var teacher = withRole("TEACHER");
        addRole(teacher, "class.teach");
        masked(get(teacher, detail), s);
        addRole(teacher, "student.view");
        assertThat(get(teacher, detail)).contains(s.email());
    }

    @Test
    void lockOnlyRoleCannotReadStaffEmail() throws Exception {
        var s = register(newEmail(), PASSWORD);
        var staff = withRole("SUPPORT");
        var locker = register(newEmail(), PASSWORD);
        addRole(locker, "user.lock");
        call(HttpMethod.GET, "/api/admin/users/" + staff.id() + "/account", locker.accessToken(), null).andExpect(status().isForbidden());
        masked(ok(HttpMethod.POST, locker, "/api/admin/users/" + staff.id() + "/lock", Map.of("reason", "x")), staff);
        assertThat(get(locker, "/api/admin/users/" + s.id() + "/account")).contains(s.email());
    }

    /** Các lớp test dùng chung DB: role tạm còn lại làm sai test đếm role theo quyền (AccountAdminTest). */
    @AfterEach
    void removeRoles() {
        for (String code : addedRoles) {
            jdbc.update("delete from user_roles where role_id = (select id from roles where code = ?)", code);
            jdbc.update("delete from role_permissions where role_id = (select id from roles where code = ?)", code);
            jdbc.update("delete from roles where code = ?", code);
        }
    }

    private void addRole(Account a, String permission) {
        String code = "T_" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        addedRoles.add(code);
        jdbc.update("insert into roles (code, name) values (?, ?)", code, code);
        jdbc.update("insert into role_permissions (role_id, permission_id) select r.id, p.id from roles r, permissions p "
                + "where r.code = ? and p.code = ?", code, permission);
        jdbc.update("insert into user_roles (user_id, role_id) select ?, id from roles where code = ?", a.id(), code);
    }

    @Test
    void ticketListsAreMaskedAndDetailIsFull() throws Exception {
        var s = register(newEmail(), PASSWORD);
        var support = withRole("SUPPORT");
        String body = ok(HttpMethod.POST, s, "/api/support/tickets", Map.of("subject", "Lỗi", "message", "x"));
        long id = json.readTree(body).at("/ticket/id").asLong();

        masked(get(support, "/api/admin/support/tickets?q=" + s.email()), s);
        masked(get(support, "/api/admin/support/students/" + s.id() + "/tickets"), s);
        assertThat(get(support, "/api/admin/support/tickets/" + id)).contains(s.email());
    }

    @Test
    void orderListIsMaskedAndDetailIsFull() throws Exception {
        var s = register(newEmail(), PASSWORD);
        var support = withRole("SUPPORT");
        String code = "ORD-" + UUID.randomUUID().toString().substring(0, 8);
        jdbc.update("insert into orders (user_id, code, status, total_vnd, expires_at, provider, created_at) "
                + "values (?, ?, 'PENDING', 1000, CURRENT_TIMESTAMP + INTERVAL '1' DAY, 'fake', CURRENT_TIMESTAMP)", s.id(), code);
        long id = jdbc.queryForObject("select id from orders where code = ?", Long.class, code);

        masked(get(support, "/api/admin/orders?email=" + s.email()), s);
        assertThat(get(support, "/api/admin/orders/" + id)).contains(s.email());
    }

    @Test
    void classListsAreMaskedForManagersAndTeachers() throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        var teacher = withRole("TEACHER");
        long course = course();
        long cls = newClass(course);
        staffOf(cls, teacher, "TEACHER");
        var one = buyer(course);
        var two = buyer(course);

        masked(get(mgr, "/api/admin/classes/waiting?courseId=" + course + "&q=" + one.email()), one);
        masked(ok(HttpMethod.POST, mgr, "/api/admin/classes/" + cls + "/members", Map.of("userId", one.id())), one);
        masked(ok(HttpMethod.POST, mgr, "/api/admin/classes/" + cls + "/members/bulk", Map.of("userIds", List.of(two.id()))), two);
        for (String body : List.of(get(mgr, "/api/classes/" + cls), get(teacher, "/api/classes/" + cls))) {
            masked(body, one);
            masked(body, two);
        }
    }
}
