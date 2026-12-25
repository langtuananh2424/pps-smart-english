package com.pps.smartenglish.placement;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.support.ApiTestBase;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** Đề đầu vào đã xuất bản và tài khoản theo role, cho các test D-262. */
abstract class PlacementFixtures extends ApiTestBase {

    static final String PASSWORD = "Password123!";
    static final String CMS = "/api/admin/cms";
    static final String PL = "/api/placement/attempts";

    Account admin;

    @BeforeEach
    void setUpPlacement() throws Exception {
        jdbc.update("update placement_config set max_retakes = null");
        jdbc.update("update question_banks set status = 'DRAFT' where purpose = 'PLACEMENT'");
        admin = withRole("ADMIN");
    }

    Account withRole(String role) throws Exception {
        var u = register(newEmail(), PASSWORD);
        jdbc.update("insert into user_roles (user_id, role_id) select ?, id from roles where code = ?", u.id(), role);
        return login(u.email(), PASSWORD);
    }

    JsonNode body(ResultActions r) throws Exception {
        return json.readTree(r.andReturn().getResponse().getContentAsString());
    }

    ResultActions asAdmin(MockHttpServletRequestBuilder req, Object body) throws Exception {
        if (body != null) {
            req.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
        }
        return send(req, admin.accessToken());
    }

    /** IELTS một câu READING, đáp án đúng là B; giới hạn 30 phút. */
    long publishedBank() throws Exception {
        var rules = new ArrayList<Map<String, Object>>();
        rules.add(Map.of("skill", "READING", "minPercent", 0, "band", 3.0));
        rules.add(Map.of("skill", "READING", "minPercent", 100, "band", 7.0));
        asAdmin(MockMvcRequestBuilders.put(CMS + "/placement/band-rules"), Map.of("rules", rules)).andExpect(status().isOk());
        long id = body(asAdmin(MockMvcRequestBuilders.post(CMS + "/placement/banks"), Map.of("title", "Đề đầu vào", "timeLimitSec", 1800))
                .andExpect(status().isCreated())).get("id").asLong();
        asAdmin(MockMvcRequestBuilders.post(CMS + "/banks/" + id + "/questions"), Map.of("type", "CHOICE_ONE", "prompt", "Câu đọc",
                "skill", "READING", "choices", List.of(Map.of("label", "A", "content", "Sai", "isCorrect", false),
                        Map.of("label", "B", "content", "Đúng", "isCorrect", true)))).andExpect(status().isCreated());
        asAdmin(MockMvcRequestBuilders.post(CMS + "/placement/banks/" + id + "/publish"), null).andExpect(status().isOk());
        return id;
    }

    JsonNode startGuest(long bank) throws Exception {
        return body(post(PL, PlacementStartBody.of(bank), newIp()).andExpect(status().isCreated()));
    }
}
