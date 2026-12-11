package com.pps.smartenglish.exercise;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.ai.AiTestSupport;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** D-154: ORDER: xếp chữ cái (join NONE) có id khối do server sinh ngẫu nhiên; mọi câu ORDER (cả xếp từ, soạn tay theo thứ tự đúng) học viên nhận thứ tự đã xáo. */
class OrderIdLeakTest extends AiTestSupport {

    private static final String WORD = "keyboard";

    private List<JsonNode> unitsFor(long bank, Account u, long qid) throws Exception {
        var res = getJson("/api/banks/" + bank, u).andExpect(status().isOk());
        for (JsonNode q : json.readTree(res.andReturn().getResponse().getContentAsString()).get("questions")) {
            if (q.get("id").asLong() == qid) {
                var out = new ArrayList<JsonNode>();
                q.get("payload").get("units").forEach(out::add);
                return out;
            }
        }
        throw new AssertionError("không thấy câu");
    }

    @Test
    void savedIdsAreNotSequentialAndLearnerOrderIsShuffled() throws Exception {
        var a = register(newEmail(), PASSWORD);
        jdbc.update("insert into user_roles (user_id, role_id) select ?, id from roles where code = 'ADMIN'", a.id());
        var admin = login(a.email(), PASSWORD);
        long bank = bank(true);
        var sequential = new ArrayList<Map<String, String>>();
        for (int i = 0; i < WORD.length(); i++) {
            sequential.add(Map.of("id", "l" + (i + 1), "text", String.valueOf(WORD.charAt(i))));
        }
        var res = postJson("/api/admin/cms/banks/" + bank + "/questions", admin, Map.of("type", "ORDER", "prompt", "Sắp xếp",
                "payload", Map.of("units", sequential, "join", "NONE"), "answerKey", Map.of("accepted", List.of(WORD)))).andExpect(status().isCreated());
        long qid = json.readTree(res.andReturn().getResponse().getContentAsString()).get("id").asLong();

        var u = student(0);
        postJson("/api/banks/" + bank + "/attempts", u, Map.of()).andExpect(status().isCreated());
        var letters = unitsFor(bank, u, qid);
        var ids = new HashSet<String>();
        letters.forEach(l -> ids.add(l.get("id").asText()));
        assertEquals(WORD.length(), ids.size(), "id không trùng");
        assertTrue(ids.stream().noneMatch(id -> id.matches("l\\d+")), "server đã thay id l1..lN do client gửi");
        var byId = new ArrayList<>(letters);
        byId.sort((x, y) -> x.get("id").asText().compareTo(y.get("id").asText()));
        var s = new StringBuilder();
        letters.forEach(l -> s.append(l.get("text").asText()));
        var t = new StringBuilder();
        byId.forEach(l -> t.append(l.get("text").asText()));
        assertNotEquals(WORD, s.toString(), "thứ tự trả cho học viên đã xáo");
        assertNotEquals(WORD, t.toString(), "xếp theo id cũng không ra từ đúng");
    }

    /** Câu xếp từ soạn tay lưu khối theo thứ tự đúng: học viên nhận thứ tự khác và id (server sinh lại) không lộ thứ tự đúng. */
    @Test
    void wordOrderQuestionIsShuffledForLearnersAndIdsDoNotRevealTheOrder() throws Exception {
        var a = register(newEmail(), PASSWORD);
        jdbc.update("insert into user_roles (user_id, role_id) select ?, id from roles where code = 'ADMIN'", a.id());
        var admin = login(a.email(), PASSWORD);
        long bank = bank(true);
        var words = List.of("She", "has", "lived", "here", "since", "2010");
        var units = new ArrayList<Map<String, String>>();
        for (int i = 0; i < words.size(); i++) {
            units.add(Map.of("id", "u" + (i + 1), "text", words.get(i)));
        }
        var res = postJson("/api/admin/cms/banks/" + bank + "/questions", admin, Map.of("type", "ORDER", "prompt", "Xếp câu",
                "payload", Map.of("units", units, "join", "SPACE"), "answerKey", Map.of("accepted", List.of(String.join(" ", words)))))
                .andExpect(status().isCreated());
        long qid = json.readTree(res.andReturn().getResponse().getContentAsString()).get("id").asLong();
        var u = student(0);
        postJson("/api/banks/" + bank + "/attempts", u, Map.of()).andExpect(status().isCreated());
        var shown = unitsFor(bank, u, qid);
        var text = new ArrayList<String>();
        var ids = new HashSet<String>();
        shown.forEach(l -> {
            text.add(l.get("text").asText());
            ids.add(l.get("id").asText());
        });
        assertNotEquals(words, text, "thứ tự lưu (thứ tự đúng) bị lộ cho học viên");
        assertEquals(6, ids.size());
        assertNotEquals(Set.of("u1", "u2", "u3", "u4", "u5", "u6"), ids, "id còn là u1..u6 theo thứ tự đúng");
        var byId = new ArrayList<JsonNode>();
        shown.forEach(byId::add);
        byId.sort(java.util.Comparator.comparing(l -> l.get("id").asText()));
        assertNotEquals(words, byId.stream().map(l -> l.get("text").asText()).toList(), "sắp theo id ra thứ tự đúng");
    }
}
