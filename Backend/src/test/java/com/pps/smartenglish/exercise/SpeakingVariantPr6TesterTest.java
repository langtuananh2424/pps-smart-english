package com.pps.smartenglish.exercise;

import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/**
 * Tester PR 6 (D-202): SPEAKING gộp 5 kiểu nói thành biến thể. Kiểm CMS tạo/sửa theo từng biến thể, chặn biến thể lệch dạng,
 * luật nhóm audio/video, phân quyền, DTO học viên và part gửi engine (AFTER_AUDIO, VIDEO_* phải là part 1 như trước khi gộp).
 */
class SpeakingVariantPr6TesterTest extends ListeningTestSupport {

    private static final String CMS = "/api/admin/cms";

    private ResultActions call(MockHttpServletRequestBuilder req, Account a, Object body) throws Exception {
        return send(req.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)), a.accessToken());
    }

    private long videoGroup(Account admin, long bank) throws Exception {
        JsonNode g = json.readTree(call(MockMvcRequestBuilders.post(CMS + "/banks/" + bank + "/groups"), admin,
                Map.of("title", "Video", "videoYoutube", "https://youtu.be/dQw4w9WgXcQ", "videoDurationSec", 300))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        return g.get("id").asLong();
    }

    private ResultActions create(Account a, long bank, String type, String variant, Long group, Map<String, Object> payload) throws Exception {
        var body = new HashMap<String, Object>(Map.of("type", type, "prompt", "Câu nói", "payload", payload));
        if (variant != null) {
            body.put("variant", variant);
        }
        if (group != null) {
            body.put("groupId", group);
        }
        return call(MockMvcRequestBuilders.post(CMS + "/banks/" + bank + "/questions"), a, body);
    }

    private static long id(ResultActions r, com.fasterxml.jackson.databind.ObjectMapper json) throws Exception {
        return json.readTree(r.andReturn().getResponse().getContentAsString()).get("id").asLong();
    }

    @Test
    void createsEveryVariantWithItsOwnPayloadAndGroup() throws Exception {
        var admin = withRole("ADMIN");
        var w = world("FREE", null);
        long video = videoGroup(admin, w.bank());
        create(admin, w.bank(), "SPEAKING", null, null, Map.of("part", 2, "prompt", "Describe.", "cueCard", java.util.List.of("Where")))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.variant").doesNotExist());
        create(admin, w.bank(), "SPEAKING", "AFTER_AUDIO", w.g1(), Map.of("prompt", "Repeat.", "maxSeconds", 30))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.variant").value("AFTER_AUDIO"));
        create(admin, w.bank(), "SPEAKING", "VIDEO_SHORT", video, Map.of("at", 10, "prompt", "Why?")).andExpect(status().isCreated());
        create(admin, w.bank(), "SPEAKING", "VIDEO_CUE", video, Map.of("at", 20, "prompt", "Describe.", "cue", "Where?")).andExpect(status().isCreated());
        create(admin, w.bank(), "SPEAKING", "VIDEO_DISCUSS", video, Map.of("at", 30, "prompt", "Which?", "instruction", "Explain."))
                .andExpect(status().isCreated());
        create(admin, w.bank(), "SPEAKING", "VIDEO_PICTURE", video, Map.of("at", 40, "prompt", "Describe the picture."))
                .andExpect(status().isCreated());
    }

    @Test
    void payloadIsCheckedAgainstTheChosenVariant() throws Exception {
        var admin = withRole("ADMIN");
        var w = world("FREE", null);
        long video = videoGroup(admin, w.bank());
        // trường của biến thể khác bị chặn
        create(admin, w.bank(), "SPEAKING", "AFTER_AUDIO", w.g1(), Map.of("prompt", "x", "at", 3)).andExpect(status().isBadRequest());
        create(admin, w.bank(), "SPEAKING", "AFTER_AUDIO", w.g1(), Map.of("prompt", "x", "part", 1)).andExpect(status().isBadRequest());
        create(admin, w.bank(), "SPEAKING", "VIDEO_SHORT", video, Map.of("prompt", "x")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.details['payload.at']").exists());
        create(admin, w.bank(), "SPEAKING", "VIDEO_SHORT", video, Map.of("at", -1, "prompt", "x")).andExpect(status().isBadRequest());
        create(admin, w.bank(), "SPEAKING", "VIDEO_SHORT", video, Map.of("at", "1:30", "prompt", "x")).andExpect(status().isBadRequest());
        create(admin, w.bank(), "SPEAKING", "VIDEO_CUE", video, Map.of("at", 5, "prompt", "x")).andExpect(status().isBadRequest());
        create(admin, w.bank(), "SPEAKING", "VIDEO_CUE", video, Map.of("at", 5, "prompt", "x", "cue", "c", "instruction", "i"))
                .andExpect(status().isBadRequest());
        create(admin, w.bank(), "SPEAKING", "VIDEO_DISCUSS", video, Map.of("at", 5, "prompt", "x")).andExpect(status().isBadRequest());
        create(admin, w.bank(), "SPEAKING", "VIDEO_PICTURE", video, Map.of("at", 5, "prompt", "x", "maxSeconds", 500))
                .andExpect(status().isBadRequest());
        create(admin, w.bank(), "SPEAKING", null, null, Map.of("prompt", "x")).andExpect(status().isBadRequest()); // tự do thiếu part
        create(admin, w.bank(), "SPEAKING", null, null, Map.of("part", 1, "prompt", "x", "at", 3)).andExpect(status().isBadRequest());
    }

    @Test
    void variantMustBelongToTheQuestionType() throws Exception {
        var admin = withRole("ADMIN");
        var w = world("FREE", null);
        long video = videoGroup(admin, w.bank());
        for (String wrong : java.util.List.of("TF", "DICTATION", "MATCHING", "NOPE", "after_audio")) {
            create(admin, w.bank(), "SPEAKING", wrong, null, Map.of("part", 1, "prompt", "x")).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.error.details.variant").exists());
        }
        create(admin, w.bank(), "GAP_FILL", "AFTER_AUDIO", w.g1(), Map.of("text", "I [[1]] here.")).andExpect(status().isBadRequest());
        create(admin, w.bank(), "TRUE_FALSE", "VIDEO_SHORT", video, Map.of("statement", "x")).andExpect(status().isBadRequest());
        create(admin, w.bank(), "MATCH", "VIDEO_CUE", video, Map.of("at", 1, "prompt", "x")).andExpect(status().isBadRequest());
        create(admin, w.bank(), "WRITING", "VIDEO_SHORT", null, Map.of("task", "x", "requiredWords", 50)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.details.variant").exists());
        // kiểu cũ đã bỏ: lỗi rõ ràng, không 500
        for (String retired : java.util.List.of("LISTEN_RECORD", "VIDEO_SHORT", "VIDEO_CUE", "VIDEO_DISCUSS", "VIDEO_PICTURE")) {
            create(admin, w.bank(), retired, null, video, Map.of("at", 1, "prompt", "x")).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.error.details.type").exists());
        }
    }

    @Test
    void groupRulesFollowTheVariant() throws Exception {
        var admin = withRole("ADMIN");
        var w = world("FREE", null);
        long video = videoGroup(admin, w.bank());
        create(admin, w.bank(), "SPEAKING", "AFTER_AUDIO", null, Map.of("prompt", "x")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.details.groupId").exists());
        create(admin, w.bank(), "SPEAKING", "AFTER_AUDIO", video, Map.of("prompt", "x")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.details.groupId", containsString("Listen and record your answer")));
        create(admin, w.bank(), "SPEAKING", "VIDEO_CUE", w.g1(), Map.of("at", 5, "prompt", "x", "cue", "c")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.details.groupId", containsString("Video reflex")));
        create(admin, w.bank(), "SPEAKING", "VIDEO_PICTURE", null, Map.of("at", 5, "prompt", "x")).andExpect(status().isBadRequest());
        // câu nói tự do không cần nhóm và vào nhóm nào cũng được như trước
        create(admin, w.bank(), "SPEAKING", null, video, Map.of("part", 1, "prompt", "x")).andExpect(status().isCreated());
    }

    @Test
    void patchingTheVariantRechecksPayloadAndGroup() throws Exception {
        var admin = withRole("ADMIN");
        var w = world("FREE", null);
        long video = videoGroup(admin, w.bank());
        long q = id(create(admin, w.bank(), "SPEAKING", "AFTER_AUDIO", w.g1(), Map.of("prompt", "Repeat.")).andExpect(status().isCreated()), json);
        String url = CMS + "/questions/" + q;
        // đổi biến thể mà giữ payload cũ: thiếu at
        call(MockMvcRequestBuilders.patch(url), admin, Map.of("variant", "VIDEO_SHORT")).andExpect(status().isBadRequest());
        // đủ payload nhưng nhóm audio không có video
        call(MockMvcRequestBuilders.patch(url), admin, Map.of("variant", "VIDEO_SHORT", "payload", Map.of("at", 5, "prompt", "x")))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.details.groupId").exists());
        call(MockMvcRequestBuilders.patch(url), admin, Map.of("variant", "VIDEO_SHORT", "payload", Map.of("at", 5, "prompt", "x"), "groupId", video))
                .andExpect(status().isOk()).andExpect(jsonPath("$.variant").value("VIDEO_SHORT"));
        // bỏ biến thể (JSON null) về nói tự do: payload phải có part
        var toFree = new HashMap<String, Object>();
        toFree.put("variant", null);
        call(MockMvcRequestBuilders.patch(url), admin, toFree).andExpect(status().isBadRequest());
        toFree.put("payload", Map.of("part", 1, "prompt", "Hi"));
        call(MockMvcRequestBuilders.patch(url), admin, toFree).andExpect(status().isOk()).andExpect(jsonPath("$.variant").doesNotExist());
        // biến thể không thuộc SPEAKING khi PATCH
        call(MockMvcRequestBuilders.patch(url), admin, Map.of("variant", "TF")).andExpect(status().isBadRequest());
        assertEquals(null, jdbc.queryForObject("select variant from questions where id = ?", String.class, q));
    }

    @Test
    void studentsAndTeachersCannotUseTheCms() throws Exception {
        var w = world("FREE", null);
        for (Account who : java.util.List.of(student(1), withRole("ASSISTANT"))) {
            create(who, w.bank(), "SPEAKING", "AFTER_AUDIO", w.g1(), Map.of("prompt", "x")).andExpect(status().isForbidden());
        }
        assertEquals(0, count("select count(*) from questions where bank_id = ? and type = 'SPEAKING'", w.bank()));
    }

    @Test
    void learnerBankViewCarriesVariantButNoGradingData() throws Exception {
        var w = world("FREE", null);
        long q = speakingQuestion(w.bank(), "AFTER_AUDIO", 9, "Repeat.", "{\"prompt\":\"Repeat.\"}", "{\"secret\":\"KEY-LEAK\"}");
        jdbc.update("update questions set group_id = ? where id = ?", w.g1(), q);
        var u = student(1);
        getJson("/api/banks/" + w.bank(), u).andExpect(status().isOk())
                .andExpect(jsonPath("$.questions[?(@.id == " + q + ")].variant").value("AFTER_AUDIO"))
                .andExpect(content().string(not(containsString("KEY-LEAK"))))
                .andExpect(content().string(not(containsString("answerKey"))));
    }

    /** Thống kê: họ luôn SPEAKING nên câu nói mọi biến thể gộp một dòng "SPEAKING" (trước PR 6 mỗi kiểu cũ một dòng). */
    @Test
    void statsFoldEverySpeakingVariantIntoOneRow() throws Exception {
        var w = world("FREE", null);
        question(w.bank(), "SPEAKING", 10, "free", "{\"part\":1,\"prompt\":\"Hi\"}", "{}");
        long a = speakingQuestion(w.bank(), "AFTER_AUDIO", 11, "audio", "{\"prompt\":\"x\"}", "{}");
        long v = speakingQuestion(w.bank(), "VIDEO_CUE", 12, "video", "{\"at\":5,\"prompt\":\"x\",\"cue\":\"c\"}", "{}");
        jdbc.update("update questions set group_id = ? where id in (?, ?)", w.g1(), a, v);
        var u = student(1);
        jdbc.update("insert into user_course_enrollments (user_id, course_id, status, starts_at, expires_at) values (?, ?, 'ACTIVE', ?, null)",
                u.id(), w.course(), java.time.OffsetDateTime.parse("2020-01-01T00:00:00Z"));
        JsonNode n = json.readTree(getJson("/api/me/courses/" + w.course() + "/exercise-stats", u).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        var speaking = new java.util.ArrayList<JsonNode>();
        n.get("byType").forEach(r -> { if ("SPEAKING".equals(r.path("type").asText())) speaking.add(r); });
        assertEquals(1, speaking.size(), n.toString());
        assertEquals(3, speaking.get(0).path("questionCount").asInt());
        assertEquals("SPEAKING", speaking.get(0).path("family").asText());
    }

    /** Trước PR 6 câu LISTEN_RECORD và VIDEO_* gửi engine part 1 (SpeakingQuestionProvider); gộp vào SPEAKING không được đổi. */
    @Test
    void recordedVariantsKeepPartOneForTheEngine() throws Exception {
        var admin = withRole("ADMIN");
        var w = world("FREE", null);
        long video = videoGroup(admin, w.bank());
        long audio = id(create(admin, w.bank(), "SPEAKING", "AFTER_AUDIO", w.g1(), Map.of("prompt", "Repeat.")).andExpect(status().isCreated()), json);
        long cue = id(create(admin, w.bank(), "SPEAKING", "VIDEO_CUE", video, Map.of("at", 5, "prompt", "x", "cue", "c")).andExpect(status().isCreated()), json);
        var u = student(5);
        long attempt = startAttempt(u, w);
        for (long q : new long[] {audio, cue}) {
            String body = getJson("/api/speaking/questions/" + q + "?attemptId=" + attempt, u).andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString();
            assertEquals(1, json.readTree(body).path("part").asInt(), "câu " + q + " phải là part 1: " + body);
        }
    }
}
