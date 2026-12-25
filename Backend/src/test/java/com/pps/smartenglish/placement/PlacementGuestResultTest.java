package com.pps.smartenglish.placement;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.support.MutableClockConfig;
import com.pps.smartenglish.support.MutableClockConfig.MutableClock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** D-262, FR-TEST-01/02: thông tin liên hệ, đọc lượt theo token. */
@Import(MutableClockConfig.class)
class PlacementGuestResultTest extends PlacementFixtures {

    @Autowired MutableClock clock;

    @AfterEach
    void resetClock() {
        clock.reset();
    }

    private ResultActions state(JsonNode started, String token) throws Exception {
        var req = get(PL + "/" + started.get("attemptId").asLong());
        if (token != null) {
            req.header("X-Placement-Token", token);
        }
        return mvc.perform(req);
    }

    @Test
    void stateShowsProgressThenResult() throws Exception {
        long bank = publishedBank();
        var started = startGuest(bank);
        String token = started.get("guestToken").asText();
        state(started, token).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("IN_PROGRESS"))
                .andExpect(jsonPath("$.remainingSec").isNumber()).andExpect(jsonPath("$.result").doesNotExist());
        mvc.perform(MockMvcRequestBuilders.post(PL + "/" + started.get("attemptId").asLong() + "/submit").header("X-Placement-Token", token))
                .andExpect(status().isOk());
        state(started, token).andExpect(jsonPath("$.status").value("SUBMITTED")).andExpect(jsonPath("$.remainingSec").value(0))
                .andExpect(jsonPath("$.result.overallBand").value(3.0));
    }

    @Test
    void stateSubmitsTheDraftWhenOverdue() throws Exception {
        long bank = publishedBank();
        var started = startGuest(bank);
        String token = started.get("guestToken").asText();
        var draft = put(PL + "/" + started.get("attemptId").asLong() + "/draft").header("X-Placement-Token", token)
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("answers", List.of(correctAnswer(started)))));
        mvc.perform(draft).andExpect(status().isOk());
        clock.set(Instant.now().plusSeconds(1800 + 31));
        state(started, token).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("SUBMITTED"))
                .andExpect(jsonPath("$.result.skills.READING.correct").value(1.0));
    }

    @Test
    void anotherGuestOrStudentCannotReadWriteOrSubmit() throws Exception {
        long bank = publishedBank();
        var mine = startGuest(bank);
        String other = startGuest(bank).get("guestToken").asText();
        String url = PL + "/" + mine.get("attemptId").asLong();
        state(mine, other).andExpect(status().isForbidden()).andExpect(jsonPath("$.error.code").value("placement_token_invalid"));
        state(mine, null).andExpect(status().isForbidden());
        var student = register(newEmail(), PASSWORD);
        send(get(url), student.accessToken()).andExpect(status().isForbidden());
        for (MockHttpServletRequestBuilder req : List.of(put(url + "/draft"), MockMvcRequestBuilders.post(url + "/submit"))) {
            mvc.perform(req.header("X-Placement-Token", other).contentType(MediaType.APPLICATION_JSON).content("{\"answers\":[]}"))
                    .andExpect(status().isForbidden());
        }
        assertEquals(0, count("select count(*) from placement_attempts where id = ? and (submitted_at is not null or draft_answers is not null)",
                mine.get("attemptId").asLong()));
        // lượt của học viên: người khác và khách nhận 404
        var owned = body(send(MockMvcRequestBuilders.post(PL).header("X-Real-IP", newIp()).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(PlacementStartBody.of(bank))), student.accessToken()));
        state(owned, other).andExpect(status().isNotFound());
        send(get(PL + "/" + owned.get("attemptId").asLong()), register(newEmail(), PASSWORD).accessToken()).andExpect(status().isNotFound());
        send(get(PL + "/" + owned.get("attemptId").asLong()), student.accessToken()).andExpect(jsonPath("$.status").value("IN_PROGRESS"));
        state(owned, null).andExpect(status().isNotFound());
        mvc.perform(get(PL + "/abc")).andExpect(status().isNotFound());
    }

    @Test
    void invalidContactIsReportedPerFieldWithoutRowOrQuota() throws Exception {
        long bank = publishedBank();
        long before = count("select count(*) from placement_attempts");
        String ip = newIp();
        for (int i = 0; i < 101; i++) {
            post(PL, Map.of("testId", bank, "fullName", " A ", "phone", "0212345678"), ip).andExpect(status().isBadRequest());
        }
        post(PL, Map.of("testId", bank), ip).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("validation_failed"))
                .andExpect(jsonPath("$.error.details.fullName").exists()).andExpect(jsonPath("$.error.details.phone").exists())
                .andExpect(jsonPath("$.error.detailCodes.fullName").value("placement_name_invalid"))
                .andExpect(jsonPath("$.error.detailCodes.phone").value("placement_phone_invalid"));
        for (String name : List.of("x".repeat(101), "An\u0000Binh")) {
            post(PL, Map.of("testId", bank, "fullName", name, "phone", "0912345678"), ip).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.error.details.fullName").exists()).andExpect(jsonPath("$.error.details.phone").doesNotExist());
        }
        post(PL, Map.of("testId", bank, "fullName", "An", "phone", "abc"), ip).andExpect(status().isBadRequest())
                .andExpect(content().string(not(containsString("abc"))))
                .andExpect(jsonPath("$.error.details.fullName").doesNotExist());
        assertEquals(before, count("select count(*) from placement_attempts"));
        post(PL, PlacementStartBody.of(bank), ip).andExpect(status().isCreated()); // chưa tốn hạn mức
    }

    @Test
    void contactIsNormalizedAndUpdatedOnResume() throws Exception {
        long bank = publishedBank();
        var student = register(newEmail(), PASSWORD);
        long id = 0;
        for (var contact : List.of(List.of("  Trần   Thị\tBình ", "+84 (912) 345.678"), List.of("Lê Văn Cường", "84-35-555-6666"))) {
            var res = body(send(MockMvcRequestBuilders.post(PL).header("X-Real-IP", newIp()).contentType(MediaType.APPLICATION_JSON)
                    .content(json.writeValueAsString(Map.of("testId", bank, "fullName", contact.get(0), "phone", contact.get(1)))),
                    student.accessToken()).andExpect(status().isCreated()));
            if (id == 0) {
                assertEquals("Trần Thị Bình 0912345678", stored(res.get("attemptId").asLong()));
            } else {
                assertEquals(id, res.get("attemptId").asLong());
            }
            id = res.get("attemptId").asLong();
        }
        assertEquals("Lê Văn Cường 0355556666", stored(id));
    }

    private String stored(long id) {
        return jdbc.queryForObject("select full_name || ' ' || phone from placement_attempts where id = ?", String.class, id);
    }

    private static Map<String, Object> correctAnswer(JsonNode started) {
        for (JsonNode q : started.get("questions")) {
            if (q.get("skill").asText().equals("READING")) {
                for (JsonNode c : q.get("choices")) {
                    if (c.get("label").asText().equals("B")) {
                        return Map.of("questionId", q.get("id").asLong(), "answer", Map.of("choiceId", c.get("id").asLong()));
                    }
                }
            }
        }
        throw new AssertionError("no READING question");
    }
}
