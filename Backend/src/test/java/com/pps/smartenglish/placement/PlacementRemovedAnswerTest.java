package com.pps.smartenglish.placement;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.support.MutableClockConfig;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** FR-TEST-01, D-270: câu bị xóa, lưu trữ trong lúc đang thi không chặn lưu nháp, nộp; không trả lại trong nháp. */
@Import(MutableClockConfig.class)
class PlacementRemovedAnswerTest extends PlacementLiveFixtures {

    private long secondReading(long bank) throws Exception {
        return question(bank, Map.of("type", "CHOICE_ONE", "prompt", "Câu đọc 2", "skill", "READING", "choices",
                List.of(Map.of("label", "A", "content", "Sai", "isCorrect", false), Map.of("label", "B", "content", "Đúng", "isCorrect", true))));
    }

    private Object pick(long question) {
        long choice = jdbc.queryForObject("select id from question_choices where question_id = ? and label = 'B'", Long.class, question);
        return Map.of("questionId", question, "answer", Map.of("choiceId", choice));
    }

    private void remove(long question, boolean delete) throws Exception {
        if (delete) {
            asAdmin(MockMvcRequestBuilders.delete(CMS + "/questions/" + question), null).andExpect(status().is2xxSuccessful());
        } else {
            jdbc.update("update questions set archived_at = CURRENT_TIMESTAMP where id = ?", question);
        }
    }

    private JsonNode startAs(long bank, Account u) throws Exception {
        return body(send(MockMvcRequestBuilders.post(PL).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(startBody(bank, null))), u.accessToken()).andExpect(status().is2xxSuccessful()));
    }

    @Test
    void singleClockAttemptIgnoresRemovedQuestion() throws Exception {
        for (boolean delete : new boolean[] {true, false}) {
            jdbc.update("update question_banks set status = 'DRAFT' where purpose = 'PLACEMENT'");
            long bank = publishedBank();
            long kept = jdbc.queryForObject("select id from questions where bank_id = ?", Long.class, bank);
            long gone = secondReading(bank);
            var u = register(newEmail(), PASSWORD);
            var t = new Taker(startAs(bank, u).get("attemptId").asLong(), null, u.accessToken());
            Object both = Map.of("answers", List.of(pick(gone), pick(kept)));
            as(t, MockMvcRequestBuilders.put(url(t, "/draft")), both).andExpect(status().isOk());
            remove(gone, delete);
            var resumed = startAs(bank, u).get("draftAnswers");
            assertEquals(1, resumed.size(), resumed.toString());
            assertEquals(kept, resumed.get(0).get("questionId").asLong());
            as(t, MockMvcRequestBuilders.put(url(t, "/draft")), both).andExpect(status().isOk());
            as(t, MockMvcRequestBuilders.post(url(t, "/submit")), both).andExpect(status().isOk());
        }
    }

    @Test
    void steppedAttemptIgnoresRemovedQuestion() throws Exception {
        for (boolean delete : new boolean[] {true, false}) {
            var e = writingBank();
            long gone = secondReading(e.bank());
            var t = guest(e);
            start(t, "READING").andExpect(status().isOk());
            Object both = Map.of("answers", List.of(pick(gone), pick(e.reading())));
            draft(t, "READING", both).andExpect(status().isOk());
            remove(gone, delete);
            var again = body(start(t, "READING").andExpect(status().isOk()));
            assertEquals(1, again.get("draft").size(), again.toString());
            assertEquals(e.reading(), again.at("/draft/0/questionId").asLong());
            draft(t, "READING", both).andExpect(status().isOk());
            ResultActions done = submit(t, "READING", both);
            done.andExpect(status().isOk());
        }
    }
}
