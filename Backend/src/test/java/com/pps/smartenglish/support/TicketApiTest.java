package com.pps.smartenglish.support;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pps.smartenglish.support.MutableClockConfig.MutableClock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** FR-SUP-02: ticket và chat với nhân viên, giờ làm việc theo cấu hình của admin (BQ-09). */
@Import(MutableClockConfig.class)
class TicketApiTest extends ApiTestBase {

    private static final String PASSWORD = "Password123!";

    @Autowired MutableClock clock;

    @AfterEach
    void resetClock() {
        clock.reset();
    }

    private Account staff(String role) throws Exception {
        var u = register(newEmail(), PASSWORD);
        jdbc.update("insert into user_roles (user_id, role_id) select ?, id from roles where code = ?", u.id(), role);
        return login(u.email(), PASSWORD);
    }

    private ResultActions postJson(String url, Account a, Object body) throws Exception {
        return send(MockMvcRequestBuilders.post(url).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)), a.accessToken());
    }

    private ResultActions putJson(String url, Account a, Object body) throws Exception {
        return send(put(url).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)), a.accessToken());
    }

    private long createTicket(Account s) throws Exception {
        String body = postJson("/api/support/tickets", s, Map.of("subject", "Không vào được bài giảng", "message", "Em bị lỗi ạ"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return json.readTree(body).at("/ticket/id").asLong();
    }

    @Test
    void studentCreatesOneActiveTicketAndSeesMessages() throws Exception {
        var s = register(newEmail(), PASSWORD);

        postJson("/api/support/tickets", s, Map.of("subject", " ", "message", "x")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/support/tickets")).andExpect(status().isUnauthorized());

        long id = createTicket(s);
        postJson("/api/support/tickets", s, Map.of("subject", "Hỏi thêm", "message", "y")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("ticket_active")).andExpect(jsonPath("$.error.details.ticketId").value(id));

        send(get("/api/support/tickets/" + id), s.accessToken()).andExpect(status().isOk())
                .andExpect(jsonPath("$.ticket.status").value("OPEN")).andExpect(jsonPath("$.ticket.assigned").value(false))
                .andExpect(jsonPath("$.messages", hasSize(1))).andExpect(jsonPath("$.messages[0].fromStaff").value(false));
        send(get("/api/support/tickets"), s.accessToken()).andExpect(jsonPath("$", hasSize(1)));

        // người khác không thấy ticket
        var other = register(newEmail(), PASSWORD);
        send(get("/api/support/tickets/" + id), other.accessToken()).andExpect(status().isNotFound());
        postJson("/api/support/tickets/" + id + "/messages", other, Map.of("body", "chen vào")).andExpect(status().isNotFound());
    }

    @Test
    void staffClaimsRepliesAndStudentIsNotified() throws Exception {
        var s = register(newEmail(), PASSWORD);
        var a = staff("SUPPORT");
        var b = staff("SUPPORT");
        long id = createTicket(s);

        send(get("/api/admin/support/tickets").param("status", "OPEN"), a.accessToken()).andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].id").value(id)).andExpect(jsonPath("$.data[0].studentId").value(s.id()));

        postJson("/api/admin/support/tickets/" + id + "/claim", a, Map.of()).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("IN_PROGRESS")).andExpect(jsonPath("$.assignedTo").value(a.id()));
        postJson("/api/admin/support/tickets/" + id + "/claim", a, Map.of()).andExpect(status().isOk()); // idempotent
        postJson("/api/admin/support/tickets/" + id + "/claim", b, Map.of()).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("ticket_taken"));
        postJson("/api/admin/support/tickets/" + id + "/messages", b, Map.of("body", "Em xin phép")).andExpect(status().isConflict());

        postJson("/api/admin/support/tickets/" + id + "/messages", a, Map.of("body", "Chào em, anh hỗ trợ đây"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.fromStaff").value(true));
        assertEquals(1, count("select count(*) from notifications where user_id = ? and type = 'TICKET_REPLY'", s.id()));
        assertEquals(1, count("select count(*) from notifications where user_id = ? and payload::text like '%/ho-so/ticket/" + id + "\"%'", s.id()));
        // nội dung tin nhắn không lọt vào thông báo
        assertEquals(0, count("select count(*) from notifications where user_id = ? and payload::text like '%anh hỗ trợ%'", s.id()));

        // học viên thấy tin của nhân viên, hỏi lại theo after chỉ nhận tin mới
        long firstId = json.readTree(send(get("/api/support/tickets/" + id), s.accessToken()).andReturn().getResponse().getContentAsString())
                .at("/messages/0/id").asLong();
        send(get("/api/support/tickets/" + id).param("after", String.valueOf(firstId)), s.accessToken()).andExpect(jsonPath("$.messages", hasSize(1)))
                .andExpect(jsonPath("$.messages[0].fromStaff").value(true)).andExpect(jsonPath("$.ticket.assigned").value(true));
        postJson("/api/support/tickets/" + id + "/messages", s, Map.of("body", "Dạ em cảm ơn")).andExpect(status().isCreated());
        send(get("/api/admin/support/tickets/" + id), a.accessToken()).andExpect(jsonPath("$.messages", hasSize(3)));
    }

    @Test
    void closeAndReopenFlow() throws Exception {
        var s = register(newEmail(), PASSWORD);
        var a = staff("SUPPORT");
        long id = createTicket(s);
        postJson("/api/admin/support/tickets/" + id + "/claim", a, Map.of()).andExpect(status().isOk());

        postJson("/api/support/tickets/" + id + "/close", s, Map.of()).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CLOSED"));
        postJson("/api/support/tickets/" + id + "/close", s, Map.of()).andExpect(status().isOk()); // idempotent
        postJson("/api/admin/support/tickets/" + id + "/messages", a, Map.of("body", "trễ")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("ticket_closed"));

        // đóng rồi thì được tạo ticket mới; nhắn tiếp vào ticket cũ thì mở lại và bỏ người nhận
        postJson("/api/support/tickets/" + id + "/messages", s, Map.of("body", "Em vẫn bị lỗi")).andExpect(status().isCreated());
        send(get("/api/support/tickets/" + id), s.accessToken()).andExpect(jsonPath("$.ticket.status").value("OPEN"))
                .andExpect(jsonPath("$.ticket.assigned").value(false));
        postJson("/api/admin/support/tickets/" + id + "/close", a, Map.of()).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CLOSED"));
        assertEquals(1, count("select count(*) from audit_logs where target_type = 'SUPPORT_TICKET' and target_id = ? and action = 'TICKET_CLAIM'", String.valueOf(id)));
        assertEquals(1, count("select count(*) from audit_logs where target_type = 'SUPPORT_TICKET' and target_id = ? and action = 'TICKET_CLOSE'", String.valueOf(id)));
    }

    @Test
    void ticketPermissionsAndStatusFilter() throws Exception {
        var s = register(newEmail(), PASSWORD);
        send(get("/api/admin/support/tickets"), s.accessToken()).andExpect(status().isForbidden());
        send(get("/api/admin/support/tickets"), staff("TEACHER").accessToken()).andExpect(status().isForbidden()); // chỉ có student.view
        send(get("/api/admin/support/tickets"), staff("ACCOUNTANT").accessToken()).andExpect(status().isForbidden());
        var support = staff("SUPPORT");
        send(get("/api/admin/support/tickets").param("status", "WRONG"), support.accessToken()).andExpect(status().isBadRequest());
        send(get("/api/admin/support/tickets/999999"), support.accessToken()).andExpect(status().isNotFound());
        mvc.perform(get("/api/admin/support/tickets")).andExpect(status().isUnauthorized());
    }

    @Test
    void workingHoursAreConfiguredByAdminAndDecideInHours() throws Exception {
        var s = register(newEmail(), PASSWORD);
        var support = staff("SUPPORT");
        var admin = staff("ADMIN");
        clock.set(Instant.parse("2026-11-18T05:00:00Z")); // thứ Tư 12:00 giờ Việt Nam (token đã cấp trước khi chỉnh đồng hồ)

        // chưa cài giờ: luôn trong giờ
        send(get("/api/support/info"), s.accessToken()).andExpect(jsonPath("$.inHours").value(true));

        send(get("/api/admin/support/settings"), support.accessToken()).andExpect(status().isOk());
        putJson("/api/admin/support/settings", support, Map.of("hours", List.of())).andExpect(status().isForbidden());

        var wed = Map.of("timezone", "Asia/Ho_Chi_Minh", "etaMessage", "Trong 1 ngày làm việc", "zaloUrl", "https://zalo.me/x", "hotline", "1900",
                "hours", List.of(Map.of("dayOfWeek", 3, "open", "08:00", "close", "17:00")));
        putJson("/api/admin/support/settings", admin, wed).andExpect(status().isOk()).andExpect(jsonPath("$.hours", hasSize(1)));
        send(get("/api/support/info"), s.accessToken()).andExpect(jsonPath("$.inHours").value(true))
                .andExpect(jsonPath("$.hotline").value("1900"));

        var late = Map.of("timezone", "Asia/Ho_Chi_Minh", "etaMessage", "Trong 1 ngày làm việc", "hotline", "1900",
                "hours", List.of(Map.of("dayOfWeek", 3, "open", "13:00", "close", "17:00")));
        putJson("/api/admin/support/settings", admin, late).andExpect(status().isOk());
        send(get("/api/support/info"), s.accessToken()).andExpect(jsonPath("$.inHours").value(false))
                .andExpect(jsonPath("$.etaMessage").value("Trong 1 ngày làm việc"));
        // ngoài giờ vẫn tạo được ticket, kèm thông tin để giao diện báo
        postJson("/api/support/tickets", s, Map.of("subject", "Hỏi", "message", "ngoài giờ")).andExpect(status().isCreated())
                .andExpect(jsonPath("$.info.inHours").value(false));

        // validate cấu hình
        putJson("/api/admin/support/settings", admin, Map.of("timezone", "Khong/Hop_Le", "hours", List.of(Map.of("dayOfWeek", 1, "open", "08:00", "close", "09:00"))))
                .andExpect(status().isBadRequest());
        putJson("/api/admin/support/settings", admin, Map.of("timezone", "Asia/Ho_Chi_Minh", "hours", List.of(Map.of("dayOfWeek", 1, "open", "10:00", "close", "09:00"))))
                .andExpect(status().isBadRequest());
        putJson("/api/admin/support/settings", admin, Map.of("timezone", "Asia/Ho_Chi_Minh", "hours", List.of(
                Map.of("dayOfWeek", 1, "open", "08:00", "close", "12:00"), Map.of("dayOfWeek", 1, "open", "11:00", "close", "17:00"))))
                .andExpect(status().isBadRequest());
        putJson("/api/admin/support/settings", admin, Map.of("hours", List.of(Map.of("dayOfWeek", 8, "open", "08:00", "close", "09:00"))))
                .andExpect(status().isBadRequest());
        // xóa giờ làm việc: về luôn trong giờ
        putJson("/api/admin/support/settings", admin, Map.of("hours", List.of())).andExpect(status().isOk());
        send(get("/api/support/info"), s.accessToken()).andExpect(jsonPath("$.inHours").value(true));
    }

    @Test
    void contactIsPublicAndSettingsAreValidated() throws Exception {
        var admin = staff("ADMIN");
        var full = Map.of("timezone", "Asia/Ho_Chi_Minh", "etaMessage", "Trong 2 giờ", "zaloUrl", " https://zalo.me/test-oa ",
                "hotline", "1900 0000", "hours", List.of());
        putJson("/api/admin/support/settings", admin, full).andExpect(status().isOk());

        // D-128: khách chưa đăng nhập xem được Zalo/hotline để liên hệ
        mvc.perform(get("/api/support/contact")).andExpect(status().isOk())
                .andExpect(jsonPath("$.zaloUrl").value("https://zalo.me/test-oa")).andExpect(jsonPath("$.hotline").value("1900 0000"))
                .andExpect(jsonPath("$.etaMessage").value("Trong 2 giờ")).andExpect(jsonPath("$.inHours").value(true));

        // link Zalo chỉ nhận https (chặn javascript:, http:), hotline chỉ số và ký tự điện thoại
        for (String bad : List.of("javascript:alert(1)", "http://zalo.me/x", "zalo.me/x", "https://zalo.me/a b")) {
            putJson("/api/admin/support/settings", admin, Map.of("zaloUrl", bad, "hours", List.of())).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.error.details.zaloUrl").exists());
        }
        for (String bad : List.of("gọi tôi", "abc", "+-()")) {
            putJson("/api/admin/support/settings", admin, Map.of("hotline", bad, "hours", List.of())).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.error.details.hotline").exists());
        }

        // để trống: nút tương ứng ẩn
        putJson("/api/admin/support/settings", admin, Map.of("zaloUrl", "", "hotline", "", "hours", List.of())).andExpect(status().isOk());
        mvc.perform(get("/api/support/contact")).andExpect(jsonPath("$.zaloUrl").value(nullValue())).andExpect(jsonPath("$.hotline").value(nullValue()));

        // xem cài đặt: người có ticket.manage hoặc support.configure; giáo viên không
        send(get("/api/admin/support/settings"), staff("TEACHER").accessToken()).andExpect(status().isForbidden());
        send(get("/api/admin/support/settings"), staff("SUPPORT").accessToken()).andExpect(status().isOk());
    }

    @Test
    void studentProfileShowsTheirTicketsOnlyForTicketStaff() throws Exception {
        var s = register(newEmail(), PASSWORD);
        var other = register(newEmail(), PASSWORD);
        var a = staff("SUPPORT");
        jdbc.update("update user_profiles set display_name = 'Chị Hỗ Trợ' where user_id = ?", a.id());
        long first = createTicket(s);
        postJson("/api/admin/support/tickets/" + first + "/claim", a, Map.of()).andExpect(status().isOk());
        postJson("/api/admin/support/tickets/" + first + "/close", a, Map.of()).andExpect(status().isOk());
        long second = createTicket(s);
        createTicket(other);

        send(get("/api/admin/support/students/" + s.id() + "/tickets"), a.accessToken()).andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2))).andExpect(jsonPath("$[0].id").value(second))
                .andExpect(jsonPath("$[0].status").value("OPEN")).andExpect(jsonPath("$[1].id").value(first))
                .andExpect(jsonPath("$[1].status").value("CLOSED")).andExpect(jsonPath("$[1].assignedTo").value(a.id()))
                .andExpect(jsonPath("$[1].assigneeName").value("Chị Hỗ Trợ"));

        // giáo viên xem được hồ sơ (student.view) nhưng không thấy ticket
        send(get("/api/admin/support/students/" + s.id() + "/tickets"), staff("TEACHER").accessToken()).andExpect(status().isForbidden());
        send(get("/api/admin/support/students/abc/tickets"), a.accessToken()).andExpect(status().isNotFound());
        send(get("/api/admin/support/students/999999999/tickets"), a.accessToken()).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void inboxFiltersByAssignee() throws Exception {
        var a = staff("SUPPORT");
        var b = staff("SUPPORT");
        jdbc.update("update user_profiles set display_name = 'Anh Bình' where user_id = ?", b.id());
        long mine = createTicket(register(newEmail(), PASSWORD));
        long theirs = createTicket(register(newEmail(), PASSWORD));
        long free = createTicket(register(newEmail(), PASSWORD));
        postJson("/api/admin/support/tickets/" + mine + "/claim", a, Map.of()).andExpect(status().isOk());
        postJson("/api/admin/support/tickets/" + theirs + "/claim", b, Map.of()).andExpect(status().isOk());

        var me = ids(send(get("/api/admin/support/tickets").param("assignee", "me").param("limit", "100"), a.accessToken()));
        assertEquals(true, me.contains(mine));
        assertEquals(false, me.contains(theirs) || me.contains(free));
        var none = ids(send(get("/api/admin/support/tickets").param("assignee", "none").param("limit", "100"), a.accessToken()));
        assertEquals(true, none.contains(free));
        assertEquals(false, none.contains(mine) || none.contains(theirs));
        send(get("/api/admin/support/tickets").param("assignee", "me").param("status", "IN_PROGRESS"), b.accessToken())
                .andExpect(jsonPath("$.data[0].id").value(theirs)).andExpect(jsonPath("$.data[0].assigneeName").value("Anh Bình"));
        // lọc theo một nhân viên cụ thể
        var byB = ids(send(get("/api/admin/support/tickets").param("assignee", String.valueOf(b.id())).param("limit", "100"), a.accessToken()));
        assertEquals(true, byB.contains(theirs));
        assertEquals(false, byB.contains(mine) || byB.contains(free));
        for (var bad : List.of("abc", "0", "-3")) {
            send(get("/api/admin/support/tickets").param("assignee", bad), a.accessToken()).andExpect(status().isBadRequest());
        }
        // danh sách người nhận để chọn ở bộ lọc: có cả hai nhân viên đã nhận, tên ưu tiên tên hiển thị
        send(get("/api/admin/support/assignees"), a.accessToken()).andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == " + b.id() + ")].name").value("Anh Bình"))
                .andExpect(jsonPath("$[?(@.id == " + a.id() + ")]").isNotEmpty());
        send(get("/api/admin/support/assignees"), staff("TEACHER").accessToken()).andExpect(status().isForbidden());
    }

    @Test
    void inboxByPageNumberSearchesIdSubjectAndStudent() throws Exception {
        var a = staff("SUPPORT");
        var s = register(newEmail(), PASSWORD);
        String tag = "tk" + UUID.randomUUID().toString().substring(0, 8);
        jdbc.update("update user_profiles set display_name = ? where user_id = ?", "Bạn " + tag, s.id());
        long first = createTicket(s);
        postJson("/api/admin/support/tickets/" + first + "/claim", a, Map.of()).andExpect(status().isOk());
        postJson("/api/admin/support/tickets/" + first + "/close", a, Map.of()).andExpect(status().isOk());
        long second = createTicket(s);
        jdbc.update("update support_tickets set subject = ? where id = ?", "Hỏi về " + tag, second);

        send(search("Bạn " + tag).param("limit", "1").param("page", "2"), a.accessToken()).andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(1))).andExpect(jsonPath("$.data[0].id").value(first)).andExpect(jsonPath("$.total").value(2));
        send(search(tag).param("status", "OPEN").param("page", "1"), a.accessToken())
                .andExpect(jsonPath("$.total").value(1)).andExpect(jsonPath("$.data[0].id").value(second));
        send(search("Hỏi về " + tag).param("page", "1"), a.accessToken()).andExpect(jsonPath("$.total").value(1));
        send(search("#" + first).param("page", "1"), a.accessToken()).andExpect(jsonPath("$.data[*].id", hasItem((int) first)));
        send(search(tag.replace("tk", "t_")).param("page", "1"), a.accessToken()).andExpect(jsonPath("$.total").value(0));
        send(search(tag), a.accessToken()).andExpect(jsonPath("$.data", hasSize(2))).andExpect(jsonPath("$.total").doesNotExist());
        send(search(tag).param("page", "0"), a.accessToken()).andExpect(status().isBadRequest());
    }

    private static MockHttpServletRequestBuilder search(String q) {
        return get("/api/admin/support/tickets").param("q", q);
    }

    private List<Long> ids(ResultActions r) throws Exception {
        var out = new java.util.ArrayList<Long>();
        json.readTree(r.andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).at("/data").forEach(n -> out.add(n.get("id").asLong()));
        return out;
    }
}
