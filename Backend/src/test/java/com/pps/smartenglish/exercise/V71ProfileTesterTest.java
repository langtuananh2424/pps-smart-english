package com.pps.smartenglish.exercise;

import com.pps.smartenglish.support.TestPostgres;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.SimpleJdbcInsert;

/**
 * Tester D-202, P0 "migration trên dữ liệu lớn": đo từng câu lệnh của V71 ở cỡ 10.000 lượt làm bài (nháp 30 câu/lượt),
 * 100.000 câu trả lời, 2.000 lượt kiểm tra đầu vào và 2.000 nhóm video. Chạy tay: -Dv71.profile=true (không chạy trên CI vì lâu).
 */
@EnabledIfSystemProperty(named = "v71.profile", matches = "true")
class V71ProfileTesterTest {

    private final DataSource dataSource = TestPostgres.freshDatabase();
    private final JdbcTemplate jdbc = new JdbcTemplate(dataSource);

    private long insert(String table, Map<String, Object> values) {
        return new SimpleJdbcInsert(jdbc).withTableName(table).usingGeneratedKeyColumns("id")
                .usingColumns(values.keySet().toArray(String[]::new)).executeAndReturnKey(values).longValue();
    }

    /** Tách script theo ';' ngoài thân $$...$$, bỏ dòng chú thích. */
    static List<String> statements(String sql) {
        StringBuilder clean = new StringBuilder();
        for (String line : sql.split("\n")) {
            if (!line.strip().startsWith("--")) {
                clean.append(line).append('\n');
            }
        }
        List<String> out = new ArrayList<>();
        boolean inBody = false;
        int start = 0;
        String s = clean.toString();
        for (int i = 0; i < s.length(); i++) {
            if (s.startsWith("$$", i)) {
                inBody = !inBody;
                i++;
            } else if (s.charAt(i) == ';' && !inBody) {
                String st = s.substring(start, i).strip();
                if (!st.isEmpty()) {
                    out.add(st);
                }
                start = i + 1;
            }
        }
        return out;
    }

    @Test
    void profileEachStatementAtTenThousandAttempts() throws Exception {
        Flyway.configure().dataSource(dataSource).locations("classpath:db/migration", "classpath:db/migration-pg").target("70").load().migrate();
        long course = insert("courses", Map.of("slug", "v71-prof", "title", "K", "status", "PUBLISHED"));
        long level = insert("course_levels", Map.of("course_id", course, "code", "A", "title", "L", "status", "PUBLISHED"));
        long topic = insert("topics", Map.of("level_id", level, "title", "T", "status", "PUBLISHED"));
        long bank = insert("question_banks", Map.of("topic_id", topic, "title", "B", "mode", "PRACTICE"));
        long user = insert("users", Map.of("email", "v71-prof@example.test"));
        long group = jdbc.queryForObject("insert into question_groups (bank_id, title, layout) values (?, 'G', "
                + "'{\"kind\":\"OPTIONS\",\"options\":[{\"id\":\"A\",\"text\":\"a\"},{\"id\":\"B\",\"text\":\"b\"}]}'::jsonb) returning id", Long.class, bank);
        // 600 câu: 1/4 IELTS ghép, 1/4 GAP_FILL chọn, 1/4 CONNECTIVE_MATCH, 1/4 câu không đổi (CHOICE_ONE)
        jdbc.update("""
                insert into questions (bank_id, group_id, type, prompt, payload, answer_key)
                select ?, case when g % 4 = 0 then ? end,
                       (array['IELTS_MATCH_INFO','GAP_FILL','CONNECTIVE_MATCH','CHOICE_ONE'])[g % 4 + 1], 'p',
                       case g % 4 when 0 then '{"statement":"s"}'::jsonb
                            when 1 then '{"text":"{1}","gaps":[{"id":"1","mode":"SELECT","options":[{"id":"A","text":"a"},{"id":"B","text":"b"}]}]}'::jsonb
                            when 2 then '{"left":[{"id":"l1","text":"x"}],"right":[{"id":"r1","text":"y"},{"id":"r2","text":"z"}]}'::jsonb
                            else null end,
                       case g % 4 when 0 then '{"option":"a"}'::jsonb when 1 then '{"gaps":{"1":{"option":"b"}}}'::jsonb
                            when 2 then '{"pairs":{"l1":"r1"}}'::jsonb else null end
                from generate_series(1, 600) g
                """, bank, group);
        long q0 = jdbc.queryForObject("select min(id) from questions", Long.class);
        String entry = """
                jsonb_build_object('questionId', ? + (g * 7 + i) % 600, 'timeSpentMs', 10,
                    'answer', case (g * 7 + i) % 4 when 0 then '{"option":"A"}'::jsonb when 1 then '{"gaps":{"1":"b"}}'::jsonb
                                                   when 2 then '{"pairs":{"l1":"r1"}}'::jsonb else '{"choiceId":1}'::jsonb end)
                """;
        jdbc.update("insert into student_exercise_attempts (bank_id, user_id, max_score, submitted_at, draft_answers) "
                + "select ?, ?, 10, current_timestamp, (select jsonb_agg(" + entry + ") from generate_series(1, 30) i) from generate_series(1, 10000) g",
                bank, user, q0);
        jdbc.update("""
                insert into student_answers (attempt_id, question_id, answer, is_correct, credit)
                select a.id, ? + (a.id * 13 + i) % 600,
                       case ((a.id * 13 + i) % 600) % 4 when 0 then '{"option":"a"}'::jsonb when 1 then '{"gaps":{"1":"B"}}'::jsonb
                                                       when 2 then '{"pairs":{"l1":"r1"}}'::jsonb else '{"choiceId":1}'::jsonb end, true, 1
                from student_exercise_attempts a, generate_series(1, 10) i
                """, q0);
        String fixed = entry.replace("?", String.valueOf(q0));
        jdbc.update("insert into placement_attempts (bank_id, user_id, started_at, time_limit_sec, deadline_at, draft_answers, answers) "
                + "select ?, ?, current_timestamp, 600, current_timestamp + interval '10 minutes', "
                + "(select jsonb_agg(" + fixed + ") from generate_series(1, 30) i), (select jsonb_agg(" + fixed + ") from generate_series(1, 30) i) "
                + "from generate_series(1, 2000) g", bank, user);
        long video = insert("question_groups", Map.of("bank_id", bank, "title", "V", "video_youtube_id", "dQw4w9WgXcQ", "video_duration_sec", 100));
        jdbc.update("insert into attempt_video_groups (attempt_id, group_id, answers) "
                + "select a.id, ?, (select jsonb_agg(" + fixed + ") from generate_series(1, 30) i) from (select id, id as g from student_exercise_attempts limit 2000) a",
                video);
        jdbc.execute("analyze");
        System.out.println("V71 profile: questions=" + jdbc.queryForObject("select count(*) from questions", Long.class)
                + " attempts=" + jdbc.queryForObject("select count(*) from student_exercise_attempts", Long.class)
                + " answers=" + jdbc.queryForObject("select count(*) from student_answers", Long.class));

        String script = new String(new ClassPathResource("db/migration/V71__question_match.sql").getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        try (Connection c = dataSource.getConnection()) {
            c.setAutoCommit(false);
            long total = System.nanoTime();
            for (String st : statements(script)) {
                long t = System.nanoTime();
                try (var ps = c.createStatement()) {
                    ps.execute(st);
                }
                long ms = (System.nanoTime() - t) / 1_000_000;
                System.out.printf("V71 profile %7d ms  %s%n", ms, st.replaceAll("\\s+", " ").substring(0, Math.min(110, st.replaceAll("\\s+", " ").length())));
            }
            System.out.println("V71 profile total " + (System.nanoTime() - total) / 1_000_000 + " ms");
            c.rollback();
        }
    }
}
