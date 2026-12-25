package com.pps.smartenglish.lms;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.pps.smartenglish.support.ApiTestBase;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.SimpleJdbcInsert;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** D-259: ghi unit vừa mở sau khi xong một mục (UnitCompletionListener). Bể kết nối đúng cỡ mặc định, chỉ rút ngắn thời gian chờ. */
@TestPropertySource(properties = {"spring.datasource.hikari.maximum-pool-size=10", "spring.datasource.hikari.connection-timeout=5000"})
class UnitCompletionTesterTest extends ApiTestBase {

    private long course;
    private long level;
    private long first;
    private long second;
    private long lesson1;
    private long lesson2;

    @BeforeEach
    void setUp() {
        course = insert("courses", Map.of("slug", "uc-" + UUID.randomUUID(), "title", "Khóa", "status", "PUBLISHED",
                "delivery_mode", "CLASS_BASED", "sequential", true));
        level = insert("course_levels", Map.of("course_id", course, "code", "A", "title", "A", "status", "PUBLISHED"));
        first = topic(0, true);
        second = topic(1, false);
        lesson1 = video(first);
        lesson2 = video(second);
    }

    /** Hai mục cuối của unit xong cùng lúc: bên commit sau phải thấy đủ cả hai. */
    @Test
    void lastTwoItemsFinishedTogetherOpenTheNextUnit() throws Exception {
        long other = video(first);
        for (int round = 0; round < 15; round++) {
            var s = learner(true);
            almostDone(s, lesson1);
            almostDone(s, other);
            assertEquals(List.of(200, 200), together(List.of(() -> finish(s, lesson1), () -> finish(s, other))));
            awaitUnitOpenings();
            assertEquals(1, opened(s, second), "lần " + round);
        }
    }

    /** Dưới cỡ bể: mỗi luồng giữ thêm kết nối thứ ba trong lúc ghi unit nên vẫn có thể khóa chéo. */
    @Test
    void fewerLearnersThanConnectionsDoNotWaitForEachOther() throws Exception {
        for (int round = 0; round < 8; round++) {
            manyLearners(9);
        }
    }

    private void manyLearners(int size) throws Exception {
        var learners = new ArrayList<Account>();
        for (int i = 0; i < size; i++) {
            var s = learner(true);
            almostDone(s, lesson1);
            learners.add(s);
        }
        long start = System.nanoTime();
        var codes = together(learners.stream().<Callable<Integer>>map(s -> () -> finish(s, lesson1)).toList());
        long ms = (System.nanoTime() - start) / 1_000_000;
        awaitUnitOpenings();
        long missing = learners.stream().filter(s -> opened(s, second) == 0).count();
        long noXp = learners.stream().filter(s -> count("select count(*) from xp_events where user_id = ?", s.id()) == 0).count();
        assertTrue(codes.stream().allMatch(c -> c == 200) && missing == 0 && noXp == 0 && ms < 5_000,
                "mã trả về " + codes + ", " + ms + " ms, thiếu dòng mở unit: " + missing + ", mất XP: " + noXp);
    }

    /** Ghi unit lỗi thì bài vẫn hoàn thành. */
    @Test
    void failureToRecordDoesNotFailTheLesson() throws Exception {
        var s = learner(true);
        almostDone(s, lesson1);
        jdbc.execute("create function uc_fail() returns trigger language plpgsql as 'begin if new.user_id = " + s.id()
                + " then raise exception ''x''; end if; return new; end'");
        jdbc.execute("create trigger uc_fail before insert on unit_openings for each row execute function uc_fail()");
        try {
            assertEquals(200, finish(s, lesson1));
            awaitUnitOpenings(); // để việc ghi lỗi chạy khi trigger còn đó
        } finally {
            jdbc.execute("drop trigger uc_fail on unit_openings");
            jdbc.execute("drop function uc_fail()");
        }
        assertEquals(0, opened(s, second));
        assertEquals(1, count("select count(*) from lesson_progress where user_id = ? and completed_at is not null", s.id()));
        assertEquals(200, read(s, lesson2)); // lần đọc sau tự ghi bù
        awaitUnitOpenings();
        assertEquals(1, opened(s, second));
    }

    /** Học thử xong unit 1 không cho vào unit 2 khi chưa mua. */
    @Test
    void finishingTheTrialUnitGivesNoAccessWithoutEnrollment() throws Exception {
        var s = learner(false);
        almostDone(s, lesson1);
        assertEquals(200, finish(s, lesson1));
        assertEquals(403, read(s, lesson2));
    }

    /** Giáo viên mở sớm, học viên học xong unit đó, giáo viên thu hồi: phải khóa lại, unit sau cũng không mở. */
    @Test
    void revokedEarlyUnlockLocksAgainEvenAfterStudying() throws Exception {
        long third = topic(2, false);
        long lesson3 = video(third);
        var s = learner(true);
        long clazz = insert("classes", Map.of("course_id", course, "name", "Lớp", "starts_on", LocalDate.now().minusDays(1),
                "ends_on", LocalDate.now().plusDays(60), "mode", "ONLINE", "capacity", 20));
        insert("class_members", Map.of("class_id", clazz, "course_id", course, "user_id", s.id(), "status", "ACTIVE",
                "live_key", course + ":" + s.id(), "joined_at", java.sql.Timestamp.valueOf("2026-01-01 00:00:00")));
        long unlock = insert("unlock_overrides", Map.of("class_id", clazz, "topic_id", second, "user_id", s.id(), "granted_by", s.id(),
                "granted_at", java.sql.Timestamp.valueOf("2026-01-01 00:00:00"), "live_key", clazz + ":" + second + ":" + s.id()));
        assertEquals(200, read(s, lesson2));
        almostDone(s, lesson2);
        assertEquals(200, finish(s, lesson2));
        awaitUnitOpenings();
        assertEquals(0, count("select count(*) from unit_openings where user_id = ?", s.id()));
        assertEquals(403, read(s, lesson3));
        jdbc.update("update unlock_overrides set revoked_at = now(), live_key = null where id = ?", unlock);
        assertEquals(403, read(s, lesson2));
    }

    private static List<Integer> together(List<Callable<Integer>> work) throws Exception {
        var barrier = new CyclicBarrier(work.size());
        try (var pool = Executors.newFixedThreadPool(work.size())) {
            var running = work.stream().map(w -> pool.submit(() -> {
                barrier.await();
                try {
                    return w.call();
                } catch (Exception e) {
                    return 0; // hết kết nối ngay ở filter
                }
            })).toList();
            var out = new ArrayList<Integer>();
            for (Future<Integer> f : running) {
                out.add(f.get());
            }
            return out;
        }
    }

    private void almostDone(Account s, long lesson) {
        jdbc.update("insert into lesson_progress (user_id, lesson_id, watched_sec, max_position_sec) values (?, ?, 59, 59)", s.id(), lesson);
    }

    private int finish(Account s, long lesson) throws Exception {
        return send(MockMvcRequestBuilders.post("/api/lessons/" + lesson + "/progress").contentType(MediaType.APPLICATION_JSON)
                .content("{\"positionSec\":60,\"watchedDeltaSec\":20}"), s.accessToken()).andReturn().getResponse().getStatus();
    }

    private int read(Account s, long lesson) throws Exception {
        return send(MockMvcRequestBuilders.get("/api/lessons/" + lesson), s.accessToken()).andReturn().getResponse().getStatus();
    }

    private int opened(Account s, long topic) {
        return count("select count(*) from unit_openings where user_id = ? and topic_id = ?", s.id(), topic);
    }

    private Account learner(boolean enrolled) throws Exception {
        var s = register(newEmail(), "Password123!");
        if (enrolled) {
            jdbc.update("insert into user_course_enrollments (user_id, course_id, status, starts_at) values (?, ?, 'ACTIVE', now() - interval '1 day')",
                    s.id(), course);
        }
        return s;
    }

    private long topic(int order, boolean trial) {
        return insert("topics", Map.of("level_id", level, "title", "Unit " + order, "is_free_trial", trial, "status", "PUBLISHED", "sort_order", order));
    }

    private long video(long topic) {
        return insert("lessons", Map.of("topic_id", topic, "type", "VOCABULARY", "title", "Bài", "status", "PUBLISHED",
                "video_source", "YOUTUBE", "video_ref", "abc", "duration_sec", 60));
    }

    private long insert(String table, Map<String, Object> cols) {
        return new SimpleJdbcInsert(jdbc).withTableName(table).usingGeneratedKeyColumns("id")
                .usingColumns(cols.keySet().toArray(String[]::new)).executeAndReturnKey(cols).longValue();
    }
}
