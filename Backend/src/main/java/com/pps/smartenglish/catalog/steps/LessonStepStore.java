package com.pps.smartenglish.catalog.steps;

import com.pps.smartenglish.shared.error.ApiException;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** Khóa dòng bài, version và tham chiếu audio (khóa ngoại giữ media không bị xóa). */
@Component
class LessonStepStore {

    private final JdbcTemplate jdbc;

    LessonStepStore(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Hai người lưu cùng lúc xếp hàng ở đây, người sau thấy version mới và nhận 409. */
    void lockForEdit(long lessonId) {
        jdbc.queryForList("select id from lessons where id = ? for update", Long.class, lessonId);
    }

    long bumpVersion(long lessonId) {
        return jdbc.queryForObject("update lessons set steps_version = steps_version + 1 where id = ? returning steps_version",
                Long.class, lessonId);
    }

    void replaceAudioReferences(long stepId, StepContent content) {
        jdbc.update("delete from lesson_step_media where step_id = ?", stepId);
        audioIds(content).forEach(id -> {
            int added = jdbc.update("insert into lesson_step_media (step_id, media_id) select ?, id from media_assets "
                    + "where id = ? and kind = 'AUDIO' and status = 'READY'", stepId, id);
            if (added == 0) {
                throw ApiException.invalid("steps", "lesson_step_audio_not_ready", id);
            }
        });
    }

    /** id → khóa kho của audio còn dùng được. */
    Map<Long, String> audioKeys(Collection<LessonStep> steps) {
        Map<Long, String> keys = new HashMap<>();
        steps.stream().flatMap(s -> audioIds(s.getContent())).distinct().forEach(id -> jdbc.query(
                "select storage_key from media_assets where id = ? and kind = 'AUDIO' and status = 'READY'",
                rs -> { keys.put(id, rs.getString(1)); }, id));
        return keys;
    }

    private static Stream<Long> audioIds(StepContent content) {
        return Stream.concat(content.lines().stream().map(StepContent.Line::audioId),
                content.questions().stream().map(StepContent.Question::audioId)).filter(Objects::nonNull).distinct();
    }
}
