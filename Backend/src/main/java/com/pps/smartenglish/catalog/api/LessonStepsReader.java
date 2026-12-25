package com.pps.smartenglish.catalog.api;

import com.pps.smartenglish.catalog.steps.StepContent;
import com.pps.smartenglish.catalog.steps.StepType;
import java.time.Duration;
import java.util.List;

/** Bước của bài theo bước (FR-LMS-05) cho module học, không lộ entity. */
public interface LessonStepsReader {

    /** contentVersion đổi khi nội dung bước đổi: tiến trình cũ của bước đó bị bỏ. */
    record Step(long id, StepType type, long contentVersion, StepContent content) {}

    record Lesson(long version, Integer estimatedMinutes, String objective, List<Step> steps) {}

    Lesson lesson(long lessonId);

    /** Link nghe ngắn hạn; null khi audio không còn dùng được. */
    String audioUrl(long mediaId, Duration ttl);
}
