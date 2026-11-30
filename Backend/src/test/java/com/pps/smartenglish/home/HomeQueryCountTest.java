package com.pps.smartenglish.home;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.ai.AiTestSupport;
import com.pps.smartenglish.support.MutableClockConfig;
import com.pps.smartenglish.support.MutableClockConfig.MutableClock;
import jakarta.persistence.EntityManagerFactory;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.hibernate.SessionFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;

@Import(MutableClockConfig.class)
@TestPropertySource(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
class HomeQueryCountTest extends AiTestSupport {
    @Autowired EntityManagerFactory emf;
    @Autowired MutableClock clock;

    private record Read(JsonNode body, long statements) {}

    @AfterEach
    void resetClock() {
        clock.reset();
    }

    @Test
    void quotaBatchesCoursesAndMatchesEachCoursesCurrentPeriod() throws Exception {
        var learner = student(5);
        var other = student(0);
        clock.set(Instant.parse("2026-06-10T05:00:00Z"));
        long weekly = course("WEEK", 20);
        enroll(learner, weekly, null);
        usage(learner, weekly, "2026-06-08", 3);
        usage(learner, weekly, "2026-06-01", 9);

        String url = "/api/me/quota";
        read(url, learner);
        var single = read(url, learner);
        assertEquals(1, single.body().get("courses").size());
        assertQuota(single.body().at("/courses/0"), "WEEK", 3, 17, "2026-06-14T17:00:00Z");

        long monthly = course("MONTH", 12);
        long unused = course("WEEK", 10);
        long expired = course("WEEK", 20);
        enroll(learner, monthly, null);
        enroll(learner, unused, null);
        enroll(learner, expired, OffsetDateTime.parse("2026-05-01T00:00:00Z"));
        usage(learner, monthly, "2026-06-01", 4);
        usage(learner, monthly, "2026-05-01", 7);
        usage(learner, unused, "2026-06-01", 6);
        usage(learner, expired, "2026-06-08", 7);
        usage(other, unused, "2026-06-08", 8);

        var multiple = read(url, learner);
        sameQueryCount(url, single, multiple);
        assertEquals(5, multiple.body().get("pool").asInt());
        Map<Long, JsonNode> courses = new HashMap<>();
        multiple.body().get("courses").forEach(row -> courses.put(row.get("courseId").asLong(), row));
        assertEquals(3, courses.size());
        assertFalse(courses.containsKey(expired));
        assertEquals(single.body().at("/courses/0"), courses.get(weekly));
        assertQuota(courses.get(monthly), "MONTH", 4, 8, "2026-06-30T17:00:00Z");
        assertQuota(courses.get(unused), "WEEK", 0, 10, "2026-06-14T17:00:00Z");
    }

    @Test
    void roadmapAndTodayKeepQueryCountsConstantAcrossLevels() throws Exception {
        var paid = student(0);
        var expired = student(0);
        long course = course("WEEK", 20);
        enroll(paid, course, null);
        enroll(expired, course, OffsetDateTime.parse("2020-02-01T00:00:00Z"));
        long firstLesson = addLevel(course, 1);
        String roadmap = "/api/me/courses/" + course + "/roadmap";
        String today = "/api/me/today?courseId=" + course;

        read(roadmap, paid);
        read(today, paid);
        var singlePaid = read(roadmap, paid);
        var singleExpired = read(roadmap, expired);
        var singleToday = read(today, paid);
        for (int i = 2; i <= 5; i++) {
            addLevel(course, i);
        }

        var manyPaid = read(roadmap, paid);
        var manyExpired = read(roadmap, expired);
        var manyToday = read(today, paid);
        sameQueryCount(roadmap + " paid", singlePaid, manyPaid);
        sameQueryCount(roadmap + " expired", singleExpired, manyExpired);
        sameQueryCount(today, singleToday, manyToday);
        assertEquals(5, manyPaid.body().get("levels").size());
        assertEquals(5, manyExpired.body().get("levels").size());
        for (int i = 0; i < 5; i++) {
            var paidTopics = manyPaid.body().at("/levels/" + i + "/topics");
            var expiredTopics = manyExpired.body().at("/levels/" + i + "/topics");
            assertFalse(paidTopics.at("/0/locked").asBoolean());
            assertFalse(paidTopics.at("/1/locked").asBoolean());
            assertFalse(expiredTopics.at("/0/locked").asBoolean());
            assertTrue(expiredTopics.at("/1/locked").asBoolean());
            assertEquals("PAYWALL", expiredTopics.at("/1/lockReason").asText());
        }
        assertEquals(singleToday.body(), manyToday.body());
        assertEquals(firstLesson, manyToday.body().at("/tasks/0/lessonId").asLong());
    }

    private Read read(String url, Account account) throws Exception {
        var statistics = emf.unwrap(SessionFactory.class).getStatistics();
        statistics.clear();
        String body = getJson(url, account).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return new Read(json.readTree(body), statistics.getPrepareStatementCount());
    }

    private static void sameQueryCount(String path, Read single, Read multiple) {
        System.out.printf("%s: %d SQL with one item, %d with several%n", path, single.statements(), multiple.statements());
        assertTrue(single.statements() > 0);
        assertEquals(single.statements(), multiple.statements(), path);
    }

    private static void assertQuota(JsonNode row, String period, int used, int remaining, String reset) {
        assertEquals(period, row.get("period").asText());
        assertEquals(used, row.get("used").asInt());
        assertEquals(remaining, row.get("remaining").asInt());
        assertEquals(Instant.parse(reset), Instant.parse(row.get("resetsAt").asText()));
    }

    private long course(String period, int quota) {
        return insert("courses", Map.of("slug", "home-count-" + UUID.randomUUID(), "title", "Khóa kiểm thử",
                "status", "PUBLISHED", "ai_period", period, "ai_period_quota", quota, "sequential", false));
    }

    private void enroll(Account learner, long course, OffsetDateTime expires) {
        jdbc.update("insert into user_course_enrollments (user_id, course_id, status, starts_at, expires_at) "
                        + "values (?, ?, 'ACTIVE', ?, ?)", learner.id(), course,
                OffsetDateTime.parse("2020-01-01T00:00:00Z"), expires);
    }

    private void usage(Account learner, long course, String start, int used) {
        jdbc.update("insert into ai_period_usage (user_id, course_id, period_start, used) values (?, ?, ?, ?)",
                learner.id(), course, LocalDate.parse(start), used);
    }

    private long addLevel(long course, int order) {
        long level = insert("course_levels", Map.of("course_id", course, "code", "L" + order,
                "title", "Level " + order, "status", "PUBLISHED", "sort_order", order));
        long trial = insert("topics", Map.of("level_id", level, "title", "Học thử", "is_free_trial", true,
                "status", "PUBLISHED", "sort_order", 1));
        long paid = insert("topics", Map.of("level_id", level, "title", "Trả phí", "is_free_trial", false,
                "status", "PUBLISHED", "sort_order", 2));
        long firstLesson = addLesson(trial);
        addLesson(paid);
        return firstLesson;
    }

    private long addLesson(long topic) {
        return insert("lessons", Map.of("topic_id", topic, "type", "CONNECTIVE_VIDEO", "title", "Bài thử",
                "status", "PUBLISHED", "video_source", "YOUTUBE", "video_ref", "abc", "duration_sec", 20));
    }
}
