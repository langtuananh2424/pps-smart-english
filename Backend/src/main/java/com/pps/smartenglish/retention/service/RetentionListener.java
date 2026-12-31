package com.pps.smartenglish.retention.service;

import com.pps.smartenglish.retention.config.RetentionProperties;
import com.pps.smartenglish.retention.service.badge.BadgeService;
import com.pps.smartenglish.shared.config.PostCommitTasks;
import com.pps.smartenglish.shared.event.AiGradingFinished;
import com.pps.smartenglish.shared.event.AttemptGradingSettled;
import com.pps.smartenglish.shared.event.ExerciseScored;
import com.pps.smartenglish.shared.event.LessonCompleted;
import com.pps.smartenglish.shared.event.VocabPracticeCompleted;
import java.math.BigDecimal;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Nghe sự kiện của lms, exercise, ai SAU KHI nơi phát đã commit (hoặc ngay nếu không có transaction) và ghi bằng
 * transaction riêng trên luồng nền (PostCommitTasks). Lỗi ở đây chỉ được log, không bao giờ làm hỏng bài học, lần nộp hay job đã thành công.
 */
@Component
public class RetentionListener {

    static final String WRITING_GRADE = "WRITING_GRADE";
    private static final Logger log = LoggerFactory.getLogger(RetentionListener.class);

    private final StreakService streak;
    private final XpService xp;
    private final NotificationService notifications;
    private final RetentionProperties props;
    private final BadgeService badges;
    private final PostCommitTasks tasks;

    RetentionListener(StreakService streak, XpService xp, NotificationService notifications, RetentionProperties props,
                      BadgeService badges, PostCommitTasks tasks) {
        this.tasks = tasks;
        this.streak = streak;
        this.xp = xp;
        this.notifications = notifications;
        this.props = props;
        this.badges = badges;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onLessonCompleted(LessonCompleted e) {
        tasks.submit("retention-lesson user=" + e.userId() + " lesson=" + e.lessonId(), e.userId(), () -> lessonCompleted(e));
    }

    private void lessonCompleted(LessonCompleted e) {
        safely("streak", () -> streak.recordActivity(e.userId()));
        safely("xp", () -> xp.grant(e.userId(), "LESSON", e.lessonId(), props.xp().lesson()));
        safely("badge", () -> badges.evaluate(e.userId())); // HV-GAME-07: sau streak và XP để thấy số mới
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onExerciseScored(ExerciseScored e) {
        tasks.submit("retention-exercise user=" + e.userId() + " attempt=" + e.attemptId(), e.userId(), () -> exerciseScored(e));
    }

    private void exerciseScored(ExerciseScored e) {
        // D-152: Luyện thêm dùng chung một bộ neo nên XP khóa theo lượt; ref âm = mã lượt, không đụng mã bộ của bài thường
        long ref = e.extra() ? -e.attemptId() : e.bankId();
        if (e.initial()) {
            safely("streak", () -> streak.recordActivity(e.userId()));
            if (!e.partial()) {
                safely("xp", () -> xp.grant(e.userId(), "EXERCISE", ref, props.xp().exercise(), e.attemptId()));
            }
        }
        // sự kiện sau khi AI chấm xong câu viết lại cũng xét thưởng điểm cao, nhưng không tính thêm ngày học
        if (e.maxScore() > 0 && e.score().multiply(BigDecimal.valueOf(100))
                .compareTo(BigDecimal.valueOf((long) props.xp().highScorePercent() * e.maxScore())) >= 0) {
            safely("xp-high", () -> xp.grant(e.userId(), "EXERCISE_HIGH", ref, props.xp().highScore(), e.attemptId()));
        }
        safely("badge", () -> badges.evaluate(e.userId())); // gồm lần AI chấm xong làm lượt thành trọn điểm
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onVocabPracticeCompleted(VocabPracticeCompleted e) {
        tasks.submit("retention-vocab user=" + e.userId() + " set=" + e.setId(), e.userId(), () -> vocabPracticeCompleted(e));
    }

    private void vocabPracticeCompleted(VocabPracticeCompleted e) {
        safely("streak", () -> streak.recordActivity(e.userId()));
        // khóa theo bộ nên luyện lại không cộng thêm (D-272)
        safely("xp", () -> xp.grant(e.userId(), XpService.VOCAB_PRACTICE, e.setId(), props.xp().vocabPractice()));
        safely("badge", () -> badges.evaluate(e.userId()));
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onAiGradingFinished(AiGradingFinished e) {
        if (WRITING_GRADE.equals(e.kind())) {
            tasks.submit("notify-writing user=" + e.userId() + " job=" + e.jobId(), e.userId(),
                    () -> safely("notify", () -> notifications.writingGraded(e.userId(), e.jobId())));
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onAttemptGradingSettled(AttemptGradingSettled e) {
        tasks.submit("notify-attempt user=" + e.userId() + " attempt=" + e.attemptId(), e.userId(),
                () -> safely("notify-attempt", () -> notifications.exerciseGraded(e.userId(), e.attemptId())));
    }

    private void safely(String what, Runnable action) {
        try {
            action.run();
        } catch (DataIntegrityViolationException e) {
            log.debug("Retention {}: skipped as duplicate (concurrent processing)", what); // bên thua cuộc đã rollback
        } catch (RuntimeException e) {
            log.warn("Retention {} failed, skipped: {}", what, e.getClass().getSimpleName()); // không ghi nội dung người dùng
        }
    }
}
