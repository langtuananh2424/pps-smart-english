package com.pps.smartenglish.placement;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** FR-ADM-06, D-262: kết quả đầu vào cho nhân sự. */
class AdminPlacementResultTest extends PlacementFixtures {

    private static final String RESULTS = "/api/admin/placement/results";

    private long bank;
    private long submitted;
    private long open;
    private Account teacher;

    @BeforeEach
    void seed() throws Exception {
        jdbc.update("delete from placement_attempts");
        bank = publishedBank();
        var first = start("Đỗ Thị Hạnh", "0903214567");
        submitted = first.get("attemptId").asLong();
        mvc.perform(MockMvcRequestBuilders.post(PL + "/" + submitted + "/submit").header("X-Placement-Token", first.get("guestToken").asText()))
                .andExpect(status().isOk());
        open = start("Phạm Minh Quân", "0358887766").get("attemptId").asLong();
        teacher = withRole("TEACHER");
    }

    private JsonNode start(String name, String phone) throws Exception {
        return body(post(PL, Map.of("testId", bank, "fullName", name, "phone", phone), newIp()).andExpect(status().isCreated()));
    }

    private ResultActions find(String query, String value) throws Exception {
        return send(get(RESULTS).param(query, value), teacher.accessToken()).andExpect(status().isOk());
    }

    @Test
    void listMasksPhoneAndDetailShowsItWithoutTokenOrAnswers() throws Exception {
        send(get(RESULTS), teacher.accessToken()).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2)).andExpect(jsonPath("$.data[0].id").value(open))
                .andExpect(jsonPath("$.data[0].status").value("IN_PROGRESS")).andExpect(jsonPath("$.data[0].guest").value(true))
                .andExpect(jsonPath("$.data[1].fullName").value("Đỗ Thị Hạnh")).andExpect(jsonPath("$.data[1].phoneMasked").value("090***4567"))
                .andExpect(jsonPath("$.data[1].testTitle").value("Đề đầu vào")).andExpect(jsonPath("$.data[1].kind").value("IELTS"))
                .andExpect(jsonPath("$.data[1].overallBand").value(3.0))
                .andExpect(content().string(not(containsString("0903214567")))).andExpect(content().string(not(containsString("0358887766"))));
        send(get(RESULTS + "/" + submitted), teacher.accessToken()).andExpect(status().isOk())
                .andExpect(jsonPath("$.phone").value("0903214567")).andExpect(jsonPath("$.skills.READING.band").value(3.0))
                .andExpect(content().string(not(containsString("Token")))).andExpect(content().string(not(containsString("answers"))));
        send(get(RESULTS + "/tests"), teacher.accessToken()).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(bank)).andExpect(jsonPath("$[0].title").value("Đề đầu vào"));
        send(get(RESULTS + "/999999999"), teacher.accessToken()).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("attempt_not_found"));
        send(get(RESULTS + "/abc"), teacher.accessToken()).andExpect(status().isNotFound());
    }

    @Test
    void searchesByNameOrPhoneAndFilters() throws Exception {
        for (String q : new String[] {"đỗ thị", "HẠNH", "+84 903 214 567", "84903214567", "090.321", "4567"}) {
            find("q", q).andExpect(jsonPath("$.data.length()").value(1)).andExpect(jsonPath("$.data[0].id").value(submitted));
        }
        find("q", "%").andExpect(jsonPath("$.data.length()").value(0));
        find("status", "IN_PROGRESS").andExpect(jsonPath("$.data.length()").value(1)).andExpect(jsonPath("$.data[0].id").value(open));
        find("status", "DONE").andExpect(jsonPath("$.data[0].id").value(submitted));
        find("testId", String.valueOf(bank)).andExpect(jsonPath("$.data.length()").value(2));
        find("testId", "999999999").andExpect(jsonPath("$.data.length()").value(0));
        for (var bad : new String[][] {{"testId", "x"}, {"status", "SUBMITTED"}, {"page", "0"}, {"page", "x"}}) {
            send(get(RESULTS).param(bad[0], bad[1]), teacher.accessToken()).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.error.details." + bad[0]).exists());
        }
    }

    @Test
    void pagesByNumberAndCursor() throws Exception {
        send(get(RESULTS).param("page", "2").param("limit", "1"), teacher.accessToken()).andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.data.length()").value(1)).andExpect(jsonPath("$.data[0].id").value(submitted));
        var first = body(send(get(RESULTS).param("limit", "1"), teacher.accessToken()));
        assertEquals(open, first.at("/data/0/id").asLong());
        find("cursor", first.get("nextCursor").asText()).andExpect(jsonPath("$.data[0].id").value(submitted));
    }

    @Test
    void onlyStaffWithViewOrGradePermissionMayRead() throws Exception {
        for (String url : new String[] {RESULTS, RESULTS + "/tests", RESULTS + "/" + submitted}) {
            mvc.perform(get(url)).andExpect(status().isUnauthorized());
            send(get(url), register(newEmail(), PASSWORD).accessToken()).andExpect(status().isForbidden());
            send(get(url), admin.accessToken()).andExpect(status().isOk());
        }
        send(get(RESULTS), withRole("SUPPORT").accessToken()).andExpect(status().isOk()); // chỉ có student.view
        asAdmin(MockMvcRequestBuilders.put("/api/admin/users/" + teacher.id() + "/permissions/student.view"), Map.of("effect", "REVOKE"))
                .andExpect(status().is2xxSuccessful());
        send(get(RESULTS), teacher.accessToken()).andExpect(status().isOk()); // còn placement.grade
    }
}
