package com.pps.smartenglish.retention;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pps.smartenglish.ai.AiTestSupport;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** FR-RET-02, HV-GAME-01: GET /api/me/xp/attempts/{id} trả XP đúng lượt vừa nộp, kèm lý do. */
class AttemptXpTest extends AiTestSupport {

    /** Bank một câu trắc nghiệm; trả [bankId, questionId, idĐúng, idSai]. */
    private long[] mcqBank() {
        long b = bank(true);
        long q = question(b, "CHOICE_ONE", 1, "p", "{}", "{}");
        long right = insert("question_choices", Map.of("question_id", q, "label", "A", "content", "đúng", "is_correct", true));
        long wrong = insert("question_choices", Map.of("question_id", q, "label", "B", "content", "sai", "is_correct", false));
        return new long[] {b, q, right, wrong};
    }

    private long submit(Account u, long[] bank, long choiceId) throws Exception {
        long attempt = idOf(postJson("/api/banks/" + bank[0] + "/attempts", u, Map.of()).andExpect(status().isCreated()), "id");
        postJson("/api/attempts/" + attempt + "/submit", u, Map.of("answers",
                List.of(Map.of("questionId", bank[1], "answer", Map.of("choiceId", choiceId))))).andExpect(status().isOk());
        return attempt;
    }

    @Test
    void firstHighScoreAttemptListsBothRewards() throws Exception {
        var u = student(0);
        var bank = mcqBank();
        long attempt = submit(u, bank, bank[2]);
        getJson("/api/me/xp/attempts/" + attempt, u).andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(2)))
                .andExpect(jsonPath("$.items[0].source").value("EXERCISE")).andExpect(jsonPath("$.items[0].xp").value(10))
                .andExpect(jsonPath("$.items[1].source").value("EXERCISE_HIGH")).andExpect(jsonPath("$.items[1].xp").value(10))
                .andExpect(jsonPath("$.total").value(20))
                .andExpect(jsonPath("$.highScorePercent").value(80));
    }

    @Test
    void lowScoreEarnsOnlyTheSubmitRewardAndLaterHighScoreEarnsTheBonusOnItsOwnAttempt() throws Exception {
        var u = student(0);
        var bank = mcqBank();
        long low = submit(u, bank, bank[3]);
        getJson("/api/me/xp/attempts/" + low, u).andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.items[0].source").value("EXERCISE")).andExpect(jsonPath("$.total").value(10));
        long high = submit(u, bank, bank[2]);
        getJson("/api/me/xp/attempts/" + high, u).andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.items[0].source").value("EXERCISE_HIGH")).andExpect(jsonPath("$.total").value(10));
        // lượt sau cùng của bộ đã nhận đủ: không còn gì để cộng
        long again = submit(u, bank, bank[2]);
        getJson("/api/me/xp/attempts/" + again, u).andExpect(jsonPath("$.items", hasSize(0))).andExpect(jsonPath("$.total").value(0));
    }

    @Test
    void anotherLearnersAttemptRevealsNothing() throws Exception {
        var owner = student(0);
        var other = student(1);
        var bank = mcqBank();
        long attempt = submit(owner, bank, bank[2]);
        getJson("/api/me/xp/attempts/" + attempt, other).andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(0))).andExpect(jsonPath("$.total").value(0));
    }

    @Test
    void lessonXpIsReportedOnlyToTheLearnerWhoEarnedIt() throws Exception {
        var owner = student(0);
        var other = student(1);
        long lessonId = 987_654_321L; // tham chiếu thuần, không cần bài thật
        getJson("/api/me/xp/lessons/" + lessonId, owner).andExpect(status().isOk()).andExpect(jsonPath("$.xp").value(0));
        insert("xp_events", Map.of("user_id", owner.id(), "source", "LESSON", "ref_id", lessonId, "xp", 5));
        getJson("/api/me/xp/lessons/" + lessonId, owner).andExpect(jsonPath("$.xp").value(5));
        getJson("/api/me/xp/lessons/" + lessonId, other).andExpect(jsonPath("$.xp").value(0));
    }

    @Test
    void requiresSignIn() throws Exception {
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/me/xp/attempts/1"))
                .andExpect(status().isUnauthorized());
    }
}
