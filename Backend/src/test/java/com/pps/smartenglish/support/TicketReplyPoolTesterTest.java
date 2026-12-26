package com.pps.smartenglish.support;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** Trả lời ticket chỉ cần một kết nối; bể còn đúng một chỗ vẫn phải xong. */
@TestPropertySource(properties = {"spring.datasource.hikari.maximum-pool-size=3", "spring.datasource.hikari.connection-timeout=2000"})
class TicketReplyPoolTesterTest extends ApiTestBase {

    @Autowired DataSource dataSource;

    private ResultActions postJson(String url, Account a, Object body) throws Exception {
        return send(MockMvcRequestBuilders.post(url).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)), a.accessToken());
    }

    @Test
    void replyNeedsOnlyOneConnection() throws Exception {
        var s = register(newEmail(), "Password123!");
        var staff = register(newEmail(), "Password123!");
        jdbc.update("insert into user_roles (user_id, role_id) select ?, id from roles where code = 'SUPPORT'", staff.id());
        staff = login(staff.email(), "Password123!");
        long id = json.readTree(postJson("/api/support/tickets", s, Map.of("subject", "Hỏi", "message", "Em hỏi"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).at("/ticket/id").asLong();

        try (var a = dataSource.getConnection(); var b = dataSource.getConnection()) {
            postJson("/api/admin/support/tickets/" + id + "/messages", staff, Map.of("body", "Chào em")).andExpect(status().isCreated());
            assertEquals(1, count("select count(*) from notifications where user_id = ? and type = 'TICKET_REPLY'", s.id()));
        }
    }
}
