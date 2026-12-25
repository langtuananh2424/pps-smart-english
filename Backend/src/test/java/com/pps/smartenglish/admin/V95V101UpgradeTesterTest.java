package com.pps.smartenglish.admin;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.pps.smartenglish.support.TestPostgres;
import java.util.List;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

/** Nâng từ V94 có dữ liệu lên bản mới nhất: không mất dữ liệu và câu ghi của bản ứng dụng cũ vẫn chạy (rolling deploy). */
class V95V101UpgradeTesterTest {

    private final DataSource ds = TestPostgres.freshDatabase();
    private final JdbcTemplate jdbc = new JdbcTemplate(ds);

    private void migrate(String target) {
        Flyway.configure().dataSource(ds).locations("classpath:db/migration", "classpath:db/migration-pg").target(target).load().migrate();
    }

    private long id(String sql, Object... args) {
        return jdbc.queryForObject(sql, Long.class, args);
    }

    /** Đúng các cột bản V94 ghi. */
    private void writeAsOldVersion(String tag) {
        long user = id("insert into users (email) values (?) returning id", tag + "@example.com");
        long course = id("insert into courses (slug, title, status) values (?, 'K', 'PUBLISHED') returning id", tag);
        long level = id("insert into course_levels (course_id, code, title, status) values (?, 'A', 'A', 'PUBLISHED') returning id", course);
        long topic = id("insert into topics (level_id, title, is_free_trial, status) values (?, 'T', false, 'PUBLISHED') returning id", level);
        long section = id("insert into topic_sections (topic_id, title, sort_order) values (?, 'S', 0) returning id", topic);
        long lesson = id("""
                insert into lessons (topic_id, type, title, status, video_source, video_ref, duration_sec, section_id)
                values (?, 'GRAMMAR', 'L', 'PUBLISHED', 'YOUTUBE', 'abc', 60, ?) returning id
                """, topic, section);
        jdbc.update("insert into lesson_progress (user_id, lesson_id, watched_sec, completed_at) values (?, ?, 60, now())", user, lesson);
        long bank = id("insert into question_banks (topic_id, title, is_trial, status) values (?, 'B', false, 'PUBLISHED') returning id", topic);
        jdbc.update("insert into student_exercise_attempts (user_id, bank_id, submitted_at, score, max_score) values (?, ?, now(), 0, 1)", user, bank);
        jdbc.update("insert into import_batches (bank_id, user_id, source, status, question_count) values (?, ?, 'PASTE', 'APPLIED', 0)", bank, user);
        long product = id("insert into products (type, name, price_vnd, status, access_days) values ('LEVEL', 'P', 1000, 'ACTIVE', 30) returning id");
        jdbc.update("insert into product_levels (product_id, level_id) values (?, ?)", product, level);
        long order = id("""
                insert into orders (user_id, code, status, total_vnd, expires_at, provider, qr_content)
                values (?, ?, 'PAID', 1000, now(), 'fake', 'qr') returning id
                """, user, tag);
        jdbc.update("insert into order_items (order_id, product_id, price_vnd) values (?, ?, 1000)", order, product);
        jdbc.update("""
                insert into user_course_enrollments (user_id, course_id, order_id, status, starts_at, expires_at)
                values (?, ?, ?, 'ACTIVE', now(), now() + interval '30 days')
                """, user, course, order);
    }

    @Test
    void backfillsOpenedUnitsOfSequentialCoursesExceptEarlyUnlocks() {
        migrate("100");
        long user = id("insert into users (email) values ('b@example.com') returning id");
        long course = id("insert into courses (slug, title, status, sequential) values ('seq', 'K', 'PUBLISHED', true) returning id");
        long level = id("insert into course_levels (course_id, code, title, status) values (?, 'A', 'A', 'PUBLISHED') returning id", course);
        long studied = unit(level, user);
        long early = unit(level, user);
        long clazz = id("insert into classes (course_id, name, starts_on, ends_on, mode, capacity) values (?, 'L', current_date, current_date, 'ONLINE', 10) returning id", course);
        jdbc.update("insert into unlock_overrides (class_id, topic_id, user_id, granted_by, granted_at, revoked_at) values (?, ?, ?, ?, now(), now())",
                clazz, early, user, user);
        migrate("latest");
        assertEquals(List.of(studied), jdbc.queryForList("select topic_id from unit_openings where user_id = ?", Long.class, user));
    }

    /** Hai câu SQL quay lui trong README phải chạy được: gỡ rồi cấp lại cms.content của giáo viên, giáo vụ. */
    @Test
    void readmeRollbackSqlRevokesAndRegrantsCmsContent() throws Exception {
        migrate("latest");
        var blocks = java.util.regex.Pattern.compile("(?s)```sql\\R(.*?)```")
                .matcher(java.nio.file.Files.readString(java.nio.file.Path.of("../README.md")))
                .results().map(m -> m.group(1)).filter(q -> q.contains("role_permissions")).toList();
        String granted = "select count(*) from role_permissions rp join roles r on r.id = rp.role_id join permissions p on p.id = rp.permission_id "
                + "where p.code = 'cms.content' and r.code in ('TEACHER', 'TRAINING_MANAGER')";
        assertEquals(2, id(granted));
        jdbc.execute(blocks.get(0));
        assertEquals(0, id(granted));
        jdbc.execute(blocks.get(1));
        assertEquals(2, id(granted));
    }

    private long unit(long level, long user) {
        long topic = id("insert into topics (level_id, title, is_free_trial, status) values (?, 'T', false, 'PUBLISHED') returning id", level);
        long bank = id("insert into question_banks (topic_id, title, is_trial, status) values (?, 'B', false, 'PUBLISHED') returning id", topic);
        jdbc.update("insert into student_exercise_attempts (user_id, bank_id) values (?, ?)", user, bank);
        return topic;
    }

    @Test
    void keepsDataAndAcceptsWritesOfThePreviousVersion() {
        migrate("94");
        writeAsOldVersion("before");
        var tables = List.of("users", "courses", "topics", "lessons", "lesson_progress", "question_banks", "student_exercise_attempts", "import_batches",
                "products", "orders", "order_items", "user_course_enrollments");
        var before = tables.stream().map(t -> id("select count(*) from " + t)).toList();
        migrate("latest");
        assertEquals(before, tables.stream().map(t -> id("select count(*) from " + t)).toList());
        assertEquals(0, id("select count(*) from user_course_enrollments where not direct"), "người mua cũ phải còn quyền trực tiếp");
        assertEquals(0, id("select count(*) from lessons where presentation <> 'VIDEO'"));
        writeAsOldVersion("after");
        assertEquals(0, id("select count(*) from user_course_enrollments where not direct"));
    }
}
