package com.pps.smartenglish.lms.repository;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** lesson_step_progress: một dòng mỗi (học viên, bài), answers là JSON trạng thái từng bước. */
@Repository
public class LessonStepStateRepository {

    private final JdbcTemplate jdbc;

    LessonStepStateRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public String find(long userId, long lessonId) {
        return jdbc.queryForList("select answers::text from lesson_step_progress where user_id = ? and lesson_id = ?",
                String.class, userId, lessonId).stream().findFirst().orElse("{}");
    }

    /** Tạo nếu chưa có rồi khóa dòng: hai request cùng lúc không đè câu trả lời của nhau. */
    public String lock(long userId, long lessonId) {
        jdbc.update("insert into lesson_step_progress (user_id, lesson_id, content_version) values (?, ?, 0) "
                + "on conflict do nothing", userId, lessonId);
        return jdbc.queryForObject("select answers::text from lesson_step_progress where user_id = ? and lesson_id = ? for update",
                String.class, userId, lessonId);
    }

    public void save(long userId, long lessonId, long stepId, long version, String answers) {
        jdbc.update("update lesson_step_progress set current_step_id = ?, content_version = ?, answers = ?::jsonb "
                + "where user_id = ? and lesson_id = ?", stepId, version, answers, userId, lessonId);
    }
}
