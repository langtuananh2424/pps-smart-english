package com.pps.smartenglish.exercise;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.ai.AiTestSupport;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/**
 * Tester D-202: đổi kiểu câu trong CMS giữa CHOICE_ONE, CHOICE_MANY, TRUE_FALSE không giữ sai biến thể/payload/đáp án của kiểu cũ;
 * biến thể, thẻ chủ đề sai bị 400; đề cho học viên có variant nhưng không có topicTags hay đáp án.
 */
class ChoiceTypeSwitchCmsApiTest extends AiTestSupport {

    private static final String CMS = "/api/admin/cms";

    private Account admin() throws Exception {
        var u = register(newEmail(), PASSWORD);
        jdbc.update("insert into user_roles (user_id, role_id) select ?, id from roles where code = 'ADMIN'", u.id());
        return login(u.email(), PASSWORD);
    }

    private JsonNode create(Account admin, long bank, Map<String, Object> body) throws Exception {
        var res = postJson(CMS + "/banks/" + bank + "/questions", admin, body).andExpect(status().isCreated());
        return json.readTree(res.andReturn().getResponse().getContentAsString());
    }

    private ResultActions patch(Account admin, long id, Map<String, Object> body) throws Exception {
        return send(MockMvcRequestBuilders.patch(CMS + "/questions/" + id).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body)), admin.accessToken());
    }

    private static Map<String, Object> choice(String label, boolean correct) {
        return Map.of("label", label, "content", "Đáp án " + label, "isCorrect", correct);
    }

    private static Map<String, Object> body(Object... kv) {
        Map<String, Object> out = new HashMap<>();
        for (int i = 0; i < kv.length; i += 2) {
            out.put((String) kv[i], kv[i + 1]);
        }
        return out;
    }

    private Map<String, Object> row(long id) {
        return jdbc.queryForMap("select type, variant, payload::text as payload, answer_key::text as key, answer_version,"
                + " array_to_string(topic_tags, ',') as tags, (select count(*) from question_choices c where c.question_id = q.id) as choices"
                + " from questions q where id = ?", id);
    }

    @Test
    void trueFalseToChoiceOneDropsVariantAndKeyOnlyWhenTheClientClearsThem() throws Exception {
        var admin = admin();
        long bank = bank(true);
        long id = create(admin, bank, Map.of("type", "TRUE_FALSE", "prompt", "The sky is green.", "variant", "TFNG",
                "payload", Map.of("statement", "S"), "answerKey", Map.of("value", "FALSE"))).get("id").asLong();

        // payload/answerKey cũ còn đó: không được lặng lẽ lưu CHOICE_ONE mang key {value}
        patch(admin, id, body("type", "CHOICE_ONE", "choices", List.of(choice("A", true), choice("B", false))))
                .andExpect(status().isBadRequest());
        assertEquals("TRUE_FALSE", row(id).get("type"));
        assertEquals("TFNG", row(id).get("variant"));

        patch(admin, id, body("type", "CHOICE_ONE", "payload", null, "answerKey", null,
                "choices", List.of(choice("A", true), choice("B", false)))).andExpect(status().isOk())
                .andExpect(jsonPath("$.type").value("CHOICE_ONE"))
                .andExpect(jsonPath("$.variant").doesNotExist());
        var r = row(id);
        assertNull(r.get("variant"));
        assertNull(r.get("payload"));
        assertNull(r.get("key"));
        assertEquals(2L, ((Number) r.get("choices")).longValue());
    }

    @Test
    void choiceManyToChoiceOneMustClearScoringAndPick() throws Exception {
        var admin = admin();
        long bank = bank(true);
        long id = create(admin, bank, Map.of("type", "CHOICE_MANY", "prompt", "Chọn hai", "payload", Map.of("scoring", "ALL", "pick", 2),
                "choices", List.of(choice("A", true), choice("B", true), choice("C", false)))).get("id").asLong();
        var one = List.of(choice("A", true), choice("B", false), choice("C", false));
        patch(admin, id, body("type", "CHOICE_ONE", "choices", one)).andExpect(status().isBadRequest());
        patch(admin, id, body("type", "CHOICE_ONE", "payload", null, "choices", one)).andExpect(status().isOk());
        assertNull(row(id).get("payload"));
        // ngược lại: CHOICE_ONE -> CHOICE_MANY với một đáp án đúng vẫn hợp lệ, payload trống mặc định PARTIAL
        patch(admin, id, body("type", "CHOICE_MANY")).andExpect(status().isOk()).andExpect(jsonPath("$.type").value("CHOICE_MANY"));
    }

    @Test
    void choiceOneToTrueFalseNeedsAVariantAndNoChoices() throws Exception {
        var admin = admin();
        long bank = bank(true);
        long id = create(admin, bank, Map.of("type", "CHOICE_ONE", "prompt", "Chọn", "topicTags", List.of("CONNECTIVE"),
                "choices", List.of(choice("A", true), choice("B", false)))).get("id").asLong();
        patch(admin, id, body("variant", "TF")).andExpect(status().isBadRequest());
        patch(admin, id, body("type", "TRUE_FALSE", "answerKey", Map.of("value", "TRUE"), "choices", List.of()))
                .andExpect(status().isBadRequest());
        patch(admin, id, body("type", "TRUE_FALSE", "variant", "TF", "answerKey", Map.of("value", "TRUE")))
                .andExpect(status().isBadRequest()); // còn lựa chọn cũ
        patch(admin, id, body("type", "TRUE_FALSE", "variant", "TF", "answerKey", Map.of("value", "TRUE"), "choices", List.of()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.variant").value("TF"));
        var r = row(id);
        assertEquals("TRUE_FALSE", r.get("type"));
        assertEquals(0L, ((Number) r.get("choices")).longValue());
        assertEquals("CONNECTIVE", r.get("tags"), "đổi kiểu không làm mất thẻ chủ đề");
    }

    @Test
    void missingScoringCountsAsPartialForTheAnswerVersion() throws Exception {
        var admin = admin();
        long bank = bank(true);
        var cs = List.of(choice("A", true), choice("B", true), choice("C", false));
        long id = create(admin, bank, Map.of("type", "CHOICE_MANY", "prompt", "Chọn", "choices", cs)).get("id").asLong();
        int v = ((Number) row(id).get("answer_version")).intValue();
        patch(admin, id, body("payload", Map.of("scoring", "PARTIAL"))).andExpect(status().isOk());
        assertEquals(v, ((Number) row(id).get("answer_version")).intValue(), "vắng scoring = PARTIAL: không đổi cách chấm");
        patch(admin, id, body("payload", null)).andExpect(status().isOk());
        assertEquals(v, ((Number) row(id).get("answer_version")).intValue());
        patch(admin, id, body("payload", Map.of("scoring", "ALL"))).andExpect(status().isOk());
        assertEquals(v + 1, ((Number) row(id).get("answer_version")).intValue());
    }

    @Test
    void changingTheVariantRevalidatesTheKeyAndBumpsTheAnswerVersion() throws Exception {
        var admin = admin();
        long bank = bank(true);
        long id = create(admin, bank, Map.of("type", "TRUE_FALSE", "prompt", "p", "variant", "TF",
                "answerKey", Map.of("value", "TRUE"))).get("id").asLong();
        int before = ((Number) row(id).get("answer_version")).intValue();
        patch(admin, id, body("variant", "YNNG")).andExpect(status().isBadRequest()); // TRUE không thuộc YNNG
        patch(admin, id, body("variant", null)).andExpect(status().isBadRequest());
        patch(admin, id, body("variant", 3)).andExpect(status().isBadRequest());
        patch(admin, id, body("variant", "TFNG")).andExpect(status().isOk());
        assertEquals("TFNG", row(id).get("variant"));
        assertEquals(before + 1, ((Number) row(id).get("answer_version")).intValue());
    }

    @Test
    void topicTagsAreValidatedOnCreateAndPatch() throws Exception {
        var admin = admin();
        long bank = bank(true);
        var choices = List.of(choice("A", true), choice("B", false));
        for (List<String> bad : List.of(List.of("CONNECTIVE", "CONNECTIVE"), List.of("connective"), List.of("VOCAB"),
                new ArrayList<>(Arrays.asList("GRAMMAR", null)), java.util.Collections.nCopies(6, "GRAMMAR"))) {
            postJson(CMS + "/banks/" + bank + "/questions", admin, body("type", "CHOICE_ONE", "prompt", "p", "choices", choices,
                    "topicTags", bad)).andExpect(status().isBadRequest());
        }
        long id = create(admin, bank, Map.of("type", "CHOICE_ONE", "prompt", "p", "choices", choices)).get("id").asLong();
        patch(admin, id, body("topicTags", List.of("GRAMMAR", "GRAMMAR"))).andExpect(status().isBadRequest());
        assertEquals("", row(id).get("tags"));
        patch(admin, id, body("topicTags", List.of("GRAMMAR", "CONNECTIVE"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.topicTags.length()").value(2));
        patch(admin, id, body("topicTags", List.of())).andExpect(status().isOk());
        assertEquals("", row(id).get("tags"));
    }

    @Test
    void studentViewHasTheVariantButNoTopicTagsOrKeys() throws Exception {
        var admin = admin();
        long bank = bank(true);
        create(admin, bank, Map.of("type", "TRUE_FALSE", "prompt", "The sky is green.", "variant", "YNNG",
                "answerKey", Map.of("value", "NOT_GIVEN"), "topicTags", List.of("GRAMMAR")));
        create(admin, bank, Map.of("type", "CHOICE_MANY", "prompt", "Chọn", "payload", Map.of("pick", 2), "topicTags", List.of("CONNECTIVE"),
                "choices", List.of(choice("A", true), choice("B", true), choice("C", false))));
        var u = student(0);
        getJson("/api/banks/" + bank, u).andExpect(status().isOk())
                .andExpect(jsonPath("$.questions[0].variant").value("YNNG"))
                .andExpect(jsonPath("$.questions[1].variant").doesNotExist())
                .andExpect(jsonPath("$.questions[1].payload.pick").value(2))
                .andExpect(content().string(not(containsString("topicTags"))))
                .andExpect(content().string(not(containsString("CONNECTIVE"))))
                .andExpect(content().string(not(containsString("NOT_GIVEN"))))
                .andExpect(content().string(not(containsString("isCorrect"))))
                .andExpect(content().string(not(containsString("answerKey"))));
    }
}
