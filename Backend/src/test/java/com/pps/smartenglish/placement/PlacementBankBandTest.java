package com.pps.smartenglish.placement;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.support.ApiTestBase;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** D-267: bảng quy đổi band riêng của đề đầu vào IELTS. */
class PlacementBankBandTest extends ApiTestBase {
    private static final String PASSWORD = "Password123!";
    private static final String CMS = "/api/admin/cms";
    private static final String BANKS = CMS + "/placement/banks";
    private static final String SHARED = CMS + "/placement/band-rules";
    private static final String ATTEMPTS = "/api/placement/attempts";

    private Account admin;
    private List<Map<String, Object>> sharedBefore;
    private final List<Long> created = new ArrayList<>();

    @BeforeEach
    void setUp() throws Exception {
        sharedBefore = jdbc.queryForList("select skill, min_percent, band from placement_band_rules");
        jdbc.update("update question_banks set status = 'DRAFT' where purpose = 'PLACEMENT'");
        jdbc.update("delete from placement_band_rules");
        jdbc.update("update placement_config set max_retakes = null");
        var u = student();
        jdbc.update("insert into user_roles (user_id, role_id) select ?, id from roles where code = 'ADMIN'", u.id());
        admin = login(u.email(), PASSWORD);
    }

    @AfterEach
    void restore() {
        for (long id : created) {
            jdbc.update("delete from placement_bank_band_rules where bank_id = ?", id);
            jdbc.update("update question_banks set status = 'DRAFT' where id = ?", id);
        }
        jdbc.update("delete from placement_band_rules");
        for (var row : sharedBefore) {
            jdbc.update("insert into placement_band_rules (skill, min_percent, band) values (?, ?, ?)",
                    row.get("skill"), row.get("min_percent"), row.get("band"));
        }
    }

    @Test
    void crudIsPerBankSortedAuditedAndRemovedWithBank() throws Exception {
        long bank = bank("IELTS");
        long other = bank("IELTS");
        call(get(url(bank)), admin, null).andExpect(status().isOk()).andExpect(content().json("[]"));
        replace(other, List.of(rule("READING", 0, 2))).andExpect(status().isOk());
        var saved = body(replace(bank, List.of(rule("READING", 90, 8), rule("GRAMMAR", 20, 3.5), rule("READING", 0, 4)))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].skill").value("GRAMMAR"))
                .andExpect(jsonPath("$[1].minPercent").value(0)).andExpect(jsonPath("$[2].band").value(8.0)));
        assertEquals(saved, body(call(get(url(bank)), admin, null)));
        replace(bank, List.of(rule("LISTENING", 10, 5))).andExpect(jsonPath("$.length()").value(1));
        replace(bank, List.of()).andExpect(content().json("[]"));
        call(get(url(other)), admin, null).andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].band").value(2.0));
        assertEquals(3, count("select count(*) from audit_logs where target_type = 'PLACEMENT_BANK_BAND_RULES' and target_id = ?", String.valueOf(bank)));
        assertEquals(0, count("select count(*) from placement_band_rules"));

        for (long invalid : List.of(bank("CEFR"), Long.MAX_VALUE)) {
            call(get(url(invalid)), admin, null).andExpect(status().isNotFound()).andExpect(jsonPath("$.error.code").value("bank_not_found"));
            replace(invalid, List.of()).andExpect(status().isNotFound()).andExpect(jsonPath("$.error.code").value("bank_not_found"));
        }

        call(delete(CMS + "/banks/" + other), admin, null).andExpect(status().is2xxSuccessful());
        assertEquals(0, count("select count(*) from placement_bank_band_rules where bank_id = ?", other));
    }

    @Test
    void rejectsInvalidRulesAndStudents() throws Exception {
        long bank = bank("IELTS");
        var u = student();
        call(get(url(bank)), u, null).andExpect(status().isForbidden());
        call(put(url(bank)), u, Map.of("rules", List.of())).andExpect(status().isForbidden());
        for (var invalid : List.of(
                List.of(rule("SPEAKING", 20, 5)),
                List.of(rule("READING", -1, 5)),
                List.of(rule("READING", 101, 5)),
                List.of(rule("READING", 20, 9.5)),
                List.of(rule("READING", 20, 5.25)),
                List.of(rule("READING", 20, 5), rule("READING", 20, 6)),
                Collections.nCopies(61, rule("READING", 20, 5)))) {
            replace(bank, invalid).andExpect(status().isBadRequest());
        }
        call(put(url(bank)), admin, Map.of()).andExpect(status().isBadRequest());
        call(get(url(bank)), admin, null).andExpect(content().json("[]"));
    }

    @Test
    void submitUsesBankTablePerSkillAndKeepsStoredBand() throws Exception {
        replaceShared(List.of(rule("READING", 0, 4), rule("READING", 100, 5), rule("GRAMMAR", 0, 3)));
        long special = bank("IELTS", "READING", "GRAMMAR");
        long plain = bank("IELTS", "READING", "GRAMMAR");
        replace(special, List.of(rule("READING", 50, 7))).andExpect(status().isOk());
        publish(special).andExpect(status().isOk());
        publish(plain).andExpect(status().isOk());

        var u = student();
        submit(start(special, u), u, Set.of("READING", "GRAMMAR"))
                .andExpect(jsonPath("$.result.skills.READING.band").value(7.0))
                .andExpect(jsonPath("$.result.skills.GRAMMAR.band").value(3.0));
        var second = student();
        submit(start(plain, second), second, Set.of("READING")).andExpect(jsonPath("$.result.skills.READING.band").value(5.0));
        var third = student();
        submit(start(special, third), third, Set.of()).andExpect(jsonPath("$.result.skills.READING.band").value(0.0));

        replace(special, List.of(rule("READING", 0, 9))).andExpect(status().isOk());
        send(get("/api/me/placement"), u.accessToken()).andExpect(jsonPath("$.result.skills.READING.band").value(7.0));
    }

    @Test
    void publishedBankCannotLoseItsOnlyTable() throws Exception {
        long bank = bank("IELTS", "READING");
        publish(bank).andExpect(status().isBadRequest());
        replace(bank, List.of(rule("READING", 0, 6))).andExpect(status().isOk());
        publish(bank).andExpect(status().isOk());

        replace(bank, List.of()).andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("placement_published_invalid"));
        replace(bank, List.of(rule("GRAMMAR", 0, 6))).andExpect(status().isConflict());
        call(get(url(bank)), admin, null).andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].skill").value("READING"));

        replaceShared(List.of(rule("READING", 0, 4)));
        replace(bank, List.of()).andExpect(status().isOk()).andExpect(content().json("[]"));
        assertTrue(count("select count(*) from audit_logs where target_type = 'PLACEMENT_BANK_BAND_RULES' and target_id = ?", String.valueOf(bank)) == 2);
    }

    private Account student() throws Exception {
        return register(newEmail(), PASSWORD);
    }

    private ResultActions call(MockHttpServletRequestBuilder req, Account account, Object payload) throws Exception {
        if (payload != null) {
            req.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(payload));
        }
        return account == null ? mvc.perform(req) : send(req, account.accessToken());
    }

    private JsonNode body(ResultActions actions) throws Exception {
        return json.readTree(actions.andReturn().getResponse().getContentAsString());
    }

    private long bank(String kind, String... skills) throws Exception {
        long bank = body(call(MockMvcRequestBuilders.post(BANKS), admin, Map.of("title", "Đề " + kind, "kind", kind, "timeLimitSec", 600))
                .andExpect(status().isCreated())).get("id").asLong();
        created.add(bank);
        for (String skill : skills) {
            call(MockMvcRequestBuilders.post(CMS + "/banks/" + bank + "/questions"), admin, Map.of("type", "CHOICE_ONE", "prompt", "Câu " + skill,
                    "skill", skill, "choices", List.of(Map.of("label", "A", "content", "Sai", "isCorrect", false),
                            Map.of("label", "B", "content", "Đúng", "isCorrect", true)))).andExpect(status().isCreated());
        }
        return bank;
    }

    private static String url(long bank) {
        return BANKS + "/" + bank + "/band-rules";
    }

    private ResultActions replace(long bank, List<?> rules) throws Exception {
        return call(put(url(bank)), admin, Map.of("rules", rules));
    }

    private void replaceShared(List<?> rules) throws Exception {
        call(put(SHARED), admin, Map.of("rules", rules)).andExpect(status().isOk());
    }

    private static Map<String, Object> rule(String skill, int percent, Number band) {
        return Map.of("skill", skill, "minPercent", percent, "band", band);
    }

    private ResultActions publish(long bank) throws Exception {
        return call(MockMvcRequestBuilders.post(BANKS + "/" + bank + "/publish"), admin, null);
    }

    private JsonNode start(long bank, Account u) throws Exception {
        return body(call(MockMvcRequestBuilders.post(ATTEMPTS).header("X-Real-IP", newIp()), u, PlacementStartBody.of(bank)).andExpect(status().isCreated()));
    }

    private ResultActions submit(JsonNode started, Account u, Set<String> correct) throws Exception {
        var answers = new ArrayList<Map<String, Object>>();
        for (JsonNode question : started.get("questions")) {
            String wanted = correct.contains(question.get("skill").asText()) ? "B" : "A";
            for (JsonNode choice : question.get("choices")) {
                if (wanted.equals(choice.get("label").asText())) {
                    answers.add(Map.of("questionId", question.get("id").asLong(), "answer", Map.of("choiceId", choice.get("id").asLong())));
                }
            }
        }
        var req = MockMvcRequestBuilders.post(ATTEMPTS + "/" + started.get("attemptId").asLong() + "/submit");
        return call(req, u, Map.of("answers", answers)).andExpect(status().isOk());
    }
}
