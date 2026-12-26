package com.pps.smartenglish.catalog.api;

import com.pps.smartenglish.catalog.steps.StepContent;
import com.pps.smartenglish.catalog.steps.StepType;
import java.time.Duration;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/** Bước của bài theo bước (FR-LMS-05) cho module học, không lộ entity. */
public interface LessonStepsReader {

    /** contentVersion đổi khi nội dung bước đổi: tiến trình cũ của bước đó bị bỏ. */
    record Step(long id, StepType type, long contentVersion, StepContent content) {}

    record Lesson(long version, Integer estimatedMinutes, String objective, List<Step> steps) {}

    Lesson lesson(long lessonId);

    /** mediaId → link nghe ngắn hạn; audio không còn dùng được thì vắng mặt. */
    Map<Long, String> audioUrls(Collection<Long> mediaIds, Duration ttl);
}
