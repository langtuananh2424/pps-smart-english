package com.pps.smartenglish.lms.service;

import com.pps.smartenglish.shared.event.ExerciseScored;
import com.pps.smartenglish.shared.event.FlashcardSetCompleted;
import com.pps.smartenglish.shared.event.LessonCompleted;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;

/** D-259: xong một mục thì ghi ngay unit vừa mở, không đợi học viên mở lộ trình (nội dung thêm sau đó không khóa lại được). */
@Component
class UnitCompletionListener {

    private static final Logger log = LoggerFactory.getLogger(UnitCompletionListener.class);

    private final JdbcTemplate jdbc;
    private final UnitUnlockService unlock;
    private final TransactionTemplate tx;

    UnitCompletionListener(JdbcTemplate jdbc, UnitUnlockService unlock, PlatformTransactionManager manager) {
        this.jdbc = jdbc;
        this.unlock = unlock;
        this.tx = new TransactionTemplate(manager);
        tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onLesson(LessonCompleted e) {
        refresh(e.userId(), "t.id = (SELECT topic_id FROM lessons WHERE id = ?)", e.lessonId());
    }

    /** Lượt nộp đầu (kể cả còn câu chờ chấm) là đủ; lần AI chấm xong không đổi điều kiện mở. */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onExercise(ExerciseScored e) {
        if (e.initial() && !e.partial()) {
            refresh(e.userId(), "(t.id = (SELECT topic_id FROM question_banks WHERE id = ?) OR t.chapter_test_bank_id = ?)",
                    e.bankId(), e.bankId());
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onFlashcards(FlashcardSetCompleted e) {
        refresh(e.userId(), "t.id = (SELECT topic_id FROM flashcard_sets WHERE id = ?)", e.setId());
    }

    private void refresh(long userId, String topic, Object... args) {
        try {
            tx.executeWithoutResult(status -> jdbc.queryForList("SELECT DISTINCT c.id FROM topics t "
                            + "JOIN course_levels lv ON lv.id = t.level_id JOIN courses c ON c.id = lv.course_id "
                            + "WHERE c.sequential AND " + topic, Long.class, args)
                    .forEach(courseId -> unlock.lockedTopicIds(userId, courseId, true))); // tự ghi unit vừa mở
        } catch (RuntimeException e) {
            log.warn("Recording opened units failed, skipped: {}", e.getClass().getSimpleName()); // việc nộp bài đã commit
        }
    }
}
