package com.pps.smartenglish.classroom;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.classroom.service.ClassService;
import com.pps.smartenglish.support.ApiTestBase;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.SimpleJdbcInsert;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Dựng dữ liệu lớp, nhân sự, buổi học cho các test API lớp (D-180). */
abstract class ClassTestBase extends ApiTestBase {

    static final String PASSWORD = "mat-khau-1";
    static final String URL = "https://meet.google.com/abc-defg-hij";

    long insert(String table, Map<String, Object> cols) {
        return new SimpleJdbcInsert(jdbc).withTableName(table).usingGeneratedKeyColumns("id")
                .usingColumns(cols.keySet().toArray(String[]::new)).executeAndReturnKey(cols).longValue();
    }

    Account withRole(String role) throws Exception {
        var u = register(newEmail(), PASSWORD);
        jdbc.update("insert into user_roles (user_id, role_id) select ?, id from roles where code = ?", u.id(), role);
        return login(u.email(), PASSWORD);
    }

    void name(Account a, String displayName) {
        jdbc.update("update user_profiles set display_name = ? where user_id = ?", displayName, a.id());
    }

    ResultActions call(HttpMethod method, String url, String token, Object body) throws Exception {
        var req = MockMvcRequestBuilders.request(method, url);
        if (body != null) {
            req.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
        }
        return send(req, token);
    }

    long course() {
        return insert("courses", Map.of("slug", "web-" + UUID.randomUUID(), "title", "Khóa " + UUID.randomUUID().toString().substring(0, 6),
                "status", "PUBLISHED", "delivery_mode", "CLASS_BASED"));
    }

    /** Lớp chạy từ 30 ngày trước đến 30 ngày sau. */
    long newClass(long courseId) {
        return insert("classes", Map.of("course_id", courseId, "name", "Lớp " + UUID.randomUUID().toString().substring(0, 4),
                "starts_on", LocalDate.now(ClassService.VN).minusDays(30), "ends_on", LocalDate.now(ClassService.VN).plusDays(30),
                "mode", "ONLINE", "capacity", 20));
    }

    void staffOf(long classId, Account a, String role) {
        jdbc.update("insert into class_staff (class_id, user_id, role, assigned_from) values (?, ?, ?, ?)", classId, a.id(), role,
                LocalDate.now(ClassService.VN).minusDays(30));
    }

    Account memberOf(long classId, long courseId) throws Exception {
        var s = register(newEmail(), PASSWORD);
        jdbc.update("insert into class_members (class_id, course_id, user_id, status, live_key, joined_at) values (?, ?, ?, 'ACTIVE', ?, CURRENT_TIMESTAMP)",
                classId, courseId, s.id(), courseId + ":" + s.id());
        return s;
    }

    /** Phút chẵn để so sánh Instant qua JSON không lệch phần lẻ. */
    static Instant at(long minutesFromNow) {
        return Instant.now().plus(minutesFromNow, ChronoUnit.MINUTES).truncatedTo(ChronoUnit.MINUTES);
    }

    Map<String, Object> group(Instant start, int minutes) {
        var m = new LinkedHashMap<String, Object>();
        m.put("startsAt", start.toString());
        m.put("endsAt", start.plus(minutes, ChronoUnit.MINUTES).toString());
        m.put("mode", "ONLINE");
        m.put("meetingUrl", URL);
        return m;
    }

    Map<String, Object> tutoring(long studentId, long assistantId, Instant start, int minutes) {
        var m = group(start, minutes);
        m.put("studentId", studentId);
        m.put("assistantId", assistantId);
        return m;
    }

    ResultActions postGroup(Account staff, long classId, Map<String, Object> body) throws Exception {
        return call(HttpMethod.POST, "/api/classes/" + classId + "/sessions", staff.accessToken(), body);
    }

    long createGroup(Account staff, long classId, Instant start, int minutes) throws Exception {
        String res = postGroup(staff, classId, group(start, minutes)).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return json.readTree(res).get(0).get("id").asLong();
    }

    long createTutoring(Account mgr, long classId, long studentId, long assistantId, Instant start, int minutes) throws Exception {
        String res = call(HttpMethod.POST, "/api/admin/classes/" + classId + "/tutoring", mgr.accessToken(), tutoring(studentId, assistantId, start, minutes))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return json.readTree(res).get("id").asLong();
    }

    JsonNode body(ResultActions r) throws Exception {
        return json.readTree(r.andReturn().getResponse().getContentAsString());
    }
}
