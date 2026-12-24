package com.pps.smartenglish.lms.service;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/** D-259: unit đã mở được theo tiến độ thì không khóa lại. Mở sớm của giáo viên không ghi ở đây vì thu hồi được. */
@Component
class UnitOpenings {

    record UnitsOpened(long userId, List<Long> topicIds) {}

    private final JdbcTemplate jdbc;

    UnitOpenings(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    Set<Long> openedTopics(long userId, long courseId) {
        return new HashSet<>(jdbc.queryForList("""
                SELECT o.topic_id FROM unit_openings o JOIN topics t ON t.id = o.topic_id JOIN course_levels lv ON lv.id = t.level_id
                WHERE o.user_id = ? AND lv.course_id = ?
                """, Long.class, userId, courseId));
    }

    /** Ghi sau commit, transaction riêng: nơi phát hiện unit vừa mở thường là luồng đọc (readOnly). Chỉ phát khi có unit chưa ghi. */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onOpened(UnitsOpened e) {
        Collection<Long> ids = e.topicIds();
        jdbc.batchUpdate("INSERT INTO unit_openings (user_id, topic_id) VALUES (?, ?) ON CONFLICT DO NOTHING",
                ids.stream().map(id -> new Object[] {e.userId(), id}).toList());
    }
}
