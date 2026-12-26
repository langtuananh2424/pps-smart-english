package com.pps.smartenglish.retention;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.ai.AiTestSupport;
import com.pps.smartenglish.retention.service.badge.BadgeService;
import com.pps.smartenglish.shared.event.LessonCompleted;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;

/** HV-GAME-07: huy hiệu học viên. */
class BadgeTest extends AiTestSupport {

    @Autowired ApplicationEventPublisher publisher;
    @Autowired BadgeService badgeService;

    private JsonNode badges(Account u) throws Exception {
        return json.readTree(getJson("/api/me/badges", u).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
    }

    private JsonNode badge(JsonNode list, String code) {
        for (JsonNode b : list.get("badges")) {
            if (code.equals(b.get("code").asText())) {
                return b;
            }
        }
        throw new AssertionError("Không có huy hiệu " + code);
    }

    private List<String> earned(Account u) {
        return jdbc.queryForList("select badge_code from user_badges where user_id = ? order by badge_code", String.class, u.id());
    }

    private long topic() {
        long c = insert("courses", Map.of("slug", "badge-" + UUID.randomUUID(), "title", "Khóa", "status", "PUBLISHED"));
        long lv = insert("course_levels", Map.of("course_id", c, "code", "A", "title", "Level A", "status", "PUBLISHED"));
        return insert("topics", Map.of("level_id", lv, "title", "Topic", "is_free_trial", true, "status", "PUBLISHED"));
    }

    private long lesson(long topicId, String status) {
        return insert("lessons", Map.of("topic_id", topicId, "type", "VOCABULARY", "title", "Bài", "status", status,
                "video_source", "YOUTUBE", "video_ref", "abc", "duration_sec", 60));
    }

    private void watch(Account u, long lessonId) {
        jdbc.update("insert into lesson_progress (user_id, lesson_id, watched_sec, max_position_sec, completed_at) values (?, ?, 60, 60, ?)",
                u.id(), lessonId, java.sql.Timestamp.from(Instant.now()));
        publisher.publishEvent(new LessonCompleted(u.id(), lessonId));
        awaitPostCommit();
    }

    @Test
    void listAwardsFromExistingProgressAndShowsHowToEarnTheRest() throws Exception {
        var u = student(0);
        jdbc.update("update user_profiles set streak_best = 7 where user_id = ?", u.id()); // chuỗi có từ trước khi có huy hiệu

        JsonNode list = badges(u);
        assertEquals(2, list.get("earnedCount").asInt());
        JsonNode s7 = badge(list, "STREAK_7");
        assertTrue(s7.get("earned").asBoolean());
        assertFalse(s7.get("seen").asBoolean());
        assertFalse(s7.get("earnedAt").isNull());
        JsonNode s30 = badge(list, "STREAK_30");
        assertFalse(s30.get("earned").asBoolean());
        assertEquals(7, s30.get("progress").asLong());
        assertEquals(30, s30.get("threshold").asLong());
        assertEquals("Học 30 ngày liên tiếp", s30.get("description").asText());
        assertEquals(List.of("STREAK_3", "STREAK_7"), earned(u));

        send(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/me/badges/seen"), u.accessToken())
                .andExpect(status().isNoContent());
        assertTrue(badge(badges(u), "STREAK_7").get("seen").asBoolean());
    }

    @Test
    void lessonEventAwardsLessonAndTopicOnlyWhenEveryPublishedLessonIsDone() throws Exception {
        var u = student(0);
        long t = topic();
        long a = lesson(t, "PUBLISHED");
        long b = lesson(t, "PUBLISHED");
        lesson(t, "DRAFT"); // bài nháp không tính vào Topic

        watch(u, a);
        assertEquals(List.of("LESSON_1"), earned(u)); // còn bài b nên chưa xong Topic

        watch(u, b);
        assertEquals(List.of("LESSON_1", "TOPIC_1"), earned(u));
    }

    @Test
    void perfectSubmitAwardsExerciseAndPerfectBadges() throws Exception {
        var u = student(0);
        long bankId = bank(true);
        long q = question(bankId, "CHOICE_ONE", 1, "p", "{}", "{}");
        long right = insert("question_choices", Map.of("question_id", q, "label", "A", "content", "đúng", "is_correct", true));
        insert("question_choices", Map.of("question_id", q, "label", "B", "content", "sai", "is_correct", false));
        long attempt = idOf(postJson("/api/banks/" + bankId + "/attempts", u, Map.of()).andExpect(status().isCreated()), "id");
        postJson("/api/attempts/" + attempt + "/submit", u, Map.of("answers",
                List.of(Map.of("questionId", q, "answer", Map.of("choiceId", right))))).andExpect(status().isOk());

        assertEquals(List.of("EXERCISE_1", "PERFECT_1"), earned(u));
    }

    @Test
    void wrongAnswerAwardsNoPerfectBadge() throws Exception {
        var u = student(0);
        long bankId = bank(true);
        long q = question(bankId, "CHOICE_ONE", 1, "p", "{}", "{}");
        insert("question_choices", Map.of("question_id", q, "label", "A", "content", "đúng", "is_correct", true));
        long wrong = insert("question_choices", Map.of("question_id", q, "label", "B", "content", "sai", "is_correct", false));
        long attempt = idOf(postJson("/api/banks/" + bankId + "/attempts", u, Map.of()).andExpect(status().isCreated()), "id");
        postJson("/api/attempts/" + attempt + "/submit", u, Map.of("answers",
                List.of(Map.of("questionId", q, "answer", Map.of("choiceId", wrong))))).andExpect(status().isOk());

        assertEquals(List.of("EXERCISE_1"), earned(u));
    }

    @Test
    void concurrentEvaluationAwardsEachBadgeOnce() throws Exception {
        var u = student(0);
        jdbc.update("update user_profiles set streak_best = 3 where user_id = ?", u.id());
        List<Callable<List<String>>> calls = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            calls.add(() -> badgeService.evaluate(u.id()));
        }
        var pool = Executors.newFixedThreadPool(8);
        try {
            int awarded = 0;
            for (var f : pool.invokeAll(calls)) {
                awarded += f.get().size();
            }
            assertEquals(1, awarded);
        } finally {
            pool.shutdownNow();
        }
        assertEquals(List.of("STREAK_3"), earned(u));
    }

    @Test
    void requiresLogin() throws Exception {
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/me/badges"))
                .andExpect(status().isUnauthorized());
    }
}
