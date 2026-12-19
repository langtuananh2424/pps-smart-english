package com.pps.smartenglish.exercise;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.ai.AiTestSupport;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** D-240: câu Đọc to từ soạn trong CMS (chuỗi âm tự lấy từ CMUdict), học viên làm bài, máy chủ chấm theo ngưỡng 80. */
class PronounceWordApiTest extends AiTestSupport {

    private static final String CMS = "/api/admin/cms";

    private Account admin() throws Exception {
        var u = register(newEmail(), PASSWORD);
        jdbc.update("insert into user_roles (user_id, role_id) select ?, id from roles where code = 'ADMIN'", u.id());
        return login(u.email(), PASSWORD);
    }

    private JsonNode body(org.springframework.test.web.servlet.ResultActions r) throws Exception {
        return json.readTree(r.andReturn().getResponse().getContentAsString());
    }

    private long word(Account admin, long bank, String word) throws Exception {
        return body(postJson(CMS + "/banks/" + bank + "/questions", admin, Map.of("type", "PRONOUNCE_WORD", "prompt", "Đọc to từ sau.",
                "payload", Map.of("word", word))).andExpect(status().isCreated())).get("id").asLong();
    }

    private static Map<String, Object> answer(long q, int score, int... phones) {
        String[] names = {"K", "AE", "T"};
        var list = new java.util.ArrayList<Map<String, Object>>();
        for (int i = 0; i < phones.length; i++) {
            list.add(Map.of("phone", names[i], "score", phones[i]));
        }
        return Map.of("questionId", q, "answer", Map.of("score", score, "phones", list));
    }

    private BigDecimal credit(long attempt, long q) {
        return jdbc.queryForObject("select credit from student_answers where attempt_id = ? and question_id = ?", BigDecimal.class, attempt, q);
    }

    @Test
    void cmsFillsPhonesAndLearnerScoresAgainstTheThreshold() throws Exception {
        var admin = admin();
        long bank = bank(true);
        long pass = word(admin, bank, "cat");
        long low = word(admin, bank, "cat");
        long forged = word(admin, bank, "cat");
        assertEquals("K AE T", jdbc.queryForObject("select payload->>'phones' from questions where id = ?", String.class, pass));

        var u = student(0);
        getJson("/api/banks/" + bank, u).andExpect(status().isOk())
                .andExpect(jsonPath("$.questions[0].type").value("PRONOUNCE_WORD"))
                .andExpect(jsonPath("$.questions[0].payload.word").value("cat"))
                .andExpect(jsonPath("$.questions[0].payload.phones").value("K AE T")); // máy khách cần chuỗi âm để chấm
        long attempt = idOf(postJson("/api/banks/" + bank + "/attempts", u, Map.of()).andExpect(status().isCreated()), "id");
        postJson("/api/attempts/" + attempt + "/submit", u, Map.of("answers", List.of(
                answer(pass, 85, 90, 80, 85),
                answer(low, 70, 70, 70, 70),
                answer(forged, 100, 20, 20, 20)))).andExpect(status().isOk())
                .andExpect(jsonPath("$.maxScore").value(3));

        assertEquals(0, BigDecimal.ONE.compareTo(credit(attempt, pass)));
        assertEquals(0, BigDecimal.ZERO.compareTo(credit(attempt, low)));
        assertEquals(0, BigDecimal.ZERO.compareTo(credit(attempt, forged)), "điểm cả từ không khớp điểm từng âm");
        getJson("/api/attempts/" + attempt, u).andExpect(status().isOk())
                .andExpect(jsonPath("$.results[0].isCorrect").value(true))
                .andExpect(jsonPath("$.results[1].isCorrect").value(false))
                .andExpect(jsonPath("$.results[1].correctAnswer.phones").value("K AE T"));
    }

    @Test
    void onlyPracticeBanksTakeTheType() throws Exception {
        var admin = admin();
        long exam = bank(true);
        jdbc.update("update question_banks set mode = 'EXAM' where id = ?", exam);
        postJson(CMS + "/banks/" + exam + "/questions", admin, Map.of("type", "PRONOUNCE_WORD", "prompt", "p", "payload", Map.of("word", "cat")))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.details.type").exists());

        long practice = bank(true);
        word(admin, practice, "cat");
        send(MockMvcRequestBuilders.patch(CMS + "/banks/" + practice).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("mode", "EXAM"))), admin.accessToken())
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.details.mode").exists());
        assertEquals("PRACTICE", jdbc.queryForObject("select mode from question_banks where id = ?", String.class, practice));
    }

    @Test
    void cmsRejectsUnknownWordsWithoutPhonesAndKeepsManualPhones() throws Exception {
        var admin = admin();
        long bank = bank(true);
        postJson(CMS + "/banks/" + bank + "/questions", admin, Map.of("type", "PRONOUNCE_WORD", "prompt", "p", "payload", Map.of("word", "zzqxw")))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.details['payload.phones']").exists());
        long q = body(postJson(CMS + "/banks/" + bank + "/questions", admin, Map.of("type", "PRONOUNCE_WORD", "prompt", "p",
                "payload", Map.of("word", "schedule", "phones", "sh eh1 jh uw l"))).andExpect(status().isCreated())).get("id").asLong();
        assertEquals("SH EH JH UW L", jdbc.queryForObject("select payload->>'phones' from questions where id = ?", String.class, q));
        postJson(CMS + "/banks/" + bank + "/questions", admin, Map.of("type", "PRONOUNCE_WORD", "prompt", "p",
                "payload", Map.of("word", "cat"), "answerKey", Map.of("score", 80))).andExpect(status().isBadRequest());
    }
}
