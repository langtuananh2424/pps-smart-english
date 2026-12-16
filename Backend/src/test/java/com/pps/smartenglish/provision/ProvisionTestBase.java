package com.pps.smartenglish.provision;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.support.ApiTestBase;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.SimpleJdbcInsert;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** Dữ liệu chung cho test FR-CLS-08 / FR-AUTH-04 (D-206). */
abstract class ProvisionTestBase extends ApiTestBase {

    static final String PASSWORD = "mat-khau-1";
    static final String BASE = "/api/admin/student-accounts";
    static final ZoneId VN = ZoneId.of("Asia/Ho_Chi_Minh");

    long insert(String table, Map<String, Object> cols) {
        return new SimpleJdbcInsert(jdbc).withTableName(table).usingGeneratedKeyColumns("id")
                .usingColumns(cols.keySet().toArray(String[]::new)).executeAndReturnKey(cols).longValue();
    }

    Account withRole(String role) throws Exception {
        var u = register(newEmail(), PASSWORD);
        jdbc.update("insert into user_roles (user_id, role_id) select ?, id from roles where code = ?", u.id(), role);
        return login(u.email(), PASSWORD);
    }

    long course(String deliveryMode) {
        return insert("courses", Map.of("slug", "prov-" + UUID.randomUUID(), "title", "Khóa " + UUID.randomUUID().toString().substring(0, 6),
                "status", "PUBLISHED", "delivery_mode", deliveryMode));
    }

    long newClass(long courseId, int capacity) {
        return insert("classes", Map.of("course_id", courseId, "name", "Lớp " + UUID.randomUUID().toString().substring(0, 4),
                "starts_on", LocalDate.now(VN).minusDays(1), "ends_on", LocalDate.now(VN).plusDays(60), "mode", "ONLINE",
                "capacity", capacity));
    }

    /** Tên đăng nhập suy ra từ email như lúc đăng ký trong ApiTestBase, để dòng khớp tài khoản đã đăng ký. */
    static Map<String, Object> row(int n, String email, String name, String dob) {
        return row(n, email == null ? null : usernameFor(email), email, name, dob);
    }

    static Map<String, Object> row(int n, String username, String email, String name, String dob) {
        var m = new LinkedHashMap<String, Object>();
        m.put("row", n);
        m.put("username", username);
        m.put("email", email);
        m.put("fullName", name);
        m.put("dateOfBirth", dob);
        return m;
    }

    static Map<String, Object> batch(long courseId, Long classId, String delivery, String mode, List<Map<String, Object>> rows) {
        var m = new LinkedHashMap<String, Object>();
        m.put("courseId", courseId);
        m.put("accessUntil", LocalDate.now(VN).plusMonths(6).toString());
        m.put("classId", classId);
        m.put("delivery", delivery);
        m.put("mode", mode);
        m.put("reissuePending", false);
        m.put("rows", new ArrayList<>(rows));
        return m;
    }

    ResultActions postJson(String url, Object body, String token) throws Exception {
        return send(MockMvcRequestBuilders.post(url).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)), token);
    }

    JsonNode body(ResultActions r) throws Exception {
        return json.readTree(r.andReturn().getResponse().getContentAsString());
    }

    JsonNode confirm(Map<String, Object> batch, String token) throws Exception {
        return body(postJson(BASE, batch, token).andExpect(status().is2xxSuccessful()));
    }

    Long userId(String email) {
        return jdbc.query("select id from users where email = ?", rs -> rs.next() ? rs.getLong(1) : null, email);
    }

    Long userIdByUsername(String username) {
        return jdbc.query("select id from users where username = ?", rs -> rs.next() ? rs.getLong(1) : null, username);
    }

    /** Token trong link mời gần nhất gửi tới email (thư gửi bất đồng bộ sau commit). */
    String inviteTokenFor(String email) {
        var captor = ArgumentCaptor.forClass(String.class);
        Mockito.verify(sender, Mockito.timeout(3000).atLeastOnce()).send(Mockito.eq(email), Mockito.anyString(), Mockito.contains("/thiet-lap-tai-khoan?token="));
        Mockito.verify(sender, Mockito.atLeastOnce()).send(Mockito.eq(email), Mockito.anyString(), captor.capture());
        String text = captor.getAllValues().stream().filter(t -> t.contains("/thiet-lap-tai-khoan?token=")).reduce((a, b) -> b).orElseThrow();
        var m = Pattern.compile("token=([A-Za-z0-9_-]+)").matcher(text);
        m.find();
        return m.group(1);
    }
}
