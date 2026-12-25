package com.pps.smartenglish.catalog.steps;

import com.pps.smartenglish.shared.error.ApiException;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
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
        content.audioIds().forEach(id -> {
            int added = jdbc.update("insert into lesson_step_media (step_id, media_id) select ?, id from media_assets "
                    + "where id = ? and kind = 'AUDIO' and status = 'READY'", stepId, id);
            if (added == 0) {
                throw ApiException.invalid("steps", "lesson_step_audio_not_ready", id);
            }
        });
    }

    /** id → khóa kho của audio còn dùng được; một truy vấn cho cả danh sách. */
    Map<Long, String> audioKeys(Collection<Long> ids) {
        Map<Long, String> keys = new HashMap<>();
        if (!ids.isEmpty()) {
            jdbc.query("select id, storage_key from media_assets where kind = 'AUDIO' and status = 'READY' and id in ("
                            + String.join(",", Collections.nCopies(ids.size(), "?")) + ")",
                    rs -> { keys.put(rs.getLong(1), rs.getString(2)); }, ids.toArray());
        }
        return keys;
    }
}
