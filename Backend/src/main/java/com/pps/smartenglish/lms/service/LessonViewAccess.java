package com.pps.smartenglish.lms.service;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cửa công khai của {@link LessonGate} cho module khác cần quyền theo bài (FR-AI-05: lưu lượt luyện phát âm một mục glossary).
 * Dùng đúng luật của trình phát bài học, không chép lại chính sách, để đổi luật xem bài là mọi nơi đổi theo.
 */
@Component
public class LessonViewAccess {

    private final LessonGate gate;

    LessonViewAccess(LessonGate gate) {
        this.gate = gate;
    }

    /** 404 lesson_not_found nếu bài không công khai; 403 lesson_locked hoặc unit_locked nếu học viên chưa được xem. */
    @Transactional(readOnly = true)
    public void require(long lessonId, long userId) {
        gate.require(lessonId, userId);
    }
}
