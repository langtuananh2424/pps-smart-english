package com.pps.smartenglish.lms.service;

import com.pps.smartenglish.shared.error.ApiException;
import com.pps.smartenglish.lms.dto.ProgressRequest;
import com.pps.smartenglish.lms.dto.ProgressResponse;
import com.pps.smartenglish.lms.repository.LessonProgressRepository;
import com.pps.smartenglish.shared.event.LessonCompleted;
import java.time.Clock;
import java.time.Instant;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** FR-LMS-03. Phát LessonCompleted ở lần hoàn thành đầu tiên để retention tính streak và XP (FR-RET-01, 02). */
@Service
public class LessonProgressService {

    /** Chu kỳ báo 15 s + 5 s sai số; delta lớn hơn bị cắt để tua nhanh không tính là xem. */
    static final int MAX_DELTA_SEC = 20;

    private final LessonGate gate;
    private final LessonProgressRepository progress;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    LessonProgressService(LessonGate gate, LessonProgressRepository progress, Clock clock, ApplicationEventPublisher events) {
        this.gate = gate;
        this.progress = progress;
        this.clock = clock;
        this.events = events;
    }

    /** Cùng cổng quyền với GET bài; chưa có dòng tiến độ thì 0/false. */
    @Transactional(readOnly = true)
    public ProgressResponse get(long userId, Long lessonId) {
        gate.require(lessonId, userId);
        return progress.findByUserIdAndLessonId(userId, lessonId)
                .map(p -> new ProgressResponse(lessonId, p.getWatchedSec(), p.getMaxPositionSec(), p.getCompletedAt() != null,
                        p.getCompletedAt()))
                .orElse(new ProgressResponse(lessonId, 0, 0, false, null));
    }

    @Transactional
    public ProgressResponse record(long userId, Long lessonId, ProgressRequest req) {
        var lesson = gate.require(lessonId, userId);
        if (lesson.steps()) {
            throw ApiException.invalid("positionSec", "lesson_is_steps");
        }
        int duration = lesson.durationSec() == null ? 0 : lesson.durationSec();
        ensureRow(userId, lessonId);
        Instant now = Instant.now(clock);
        progress.addProgress(userId, lessonId, Math.min(req.watchedDeltaSec(), MAX_DELTA_SEC), req.positionSec(), now);
        if (progress.markCompleted(userId, lessonId, lesson.courseId(), duration, now) == 1) {
            events.publishEvent(new LessonCompleted(userId, lessonId)); // retention nghe sau commit
        }
        return current(userId, lessonId);
    }

    /** Bài theo bước vừa có hoạt động: cập nhật "học tiếp" như khi xem video. Người gọi đã qua cổng quyền. */
    @Transactional
    public void touch(long userId, long lessonId) {
        ensureRow(userId, lessonId);
        progress.addProgress(userId, lessonId, 0, 0, Instant.now(clock));
    }

    /** Cùng đường ghi hoàn thành và sự kiện như video. Người gọi đã kiểm đủ các bước. */
    @Transactional
    public ProgressResponse completeSteps(long userId, long lessonId) {
        ensureRow(userId, lessonId);
        if (progress.markStepsCompleted(userId, lessonId, Instant.now(clock)) == 1) {
            events.publishEvent(new LessonCompleted(userId, lessonId));
        }
        return current(userId, lessonId);
    }

    private void ensureRow(long userId, long lessonId) {
        try {
            progress.createIfAbsent(userId, lessonId);
        } catch (DataIntegrityViolationException ignored) {
            // request đồng thời đã tạo dòng trước
        }
    }

    private ProgressResponse current(long userId, long lessonId) {
        var p = progress.findByUserIdAndLessonId(userId, lessonId).orElseThrow();
        return new ProgressResponse(lessonId, p.getWatchedSec(), p.getMaxPositionSec(), p.getCompletedAt() != null,
                p.getCompletedAt());
    }
}
