package com.pps.smartenglish.lms.api;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Đọc tiến độ bài giảng cho module khác; tên cột/trường của lms không lọt ra ngoài. */
public interface LessonProgressReader {

    record Progress(boolean completed, int watchedSec, int maxPositionSec, Instant updatedAt) {}

    /** Khóa map là lessonId; bài chưa xem không có trong map. */
    Map<Long, Progress> byLesson(long userId, Collection<Long> lessonIds);

    /** Id bài hoàn thành trong [from, to). */
    Set<Long> completedBetween(long userId, Collection<Long> lessonIds, Instant from, Instant to);

    /** Số bài đã xong (đang hiển thị) theo khóa. */
    Map<Long, Long> completedCountByCourse(long userId, Collection<Long> courseIds);

    /** Lần cập nhật tiến độ gần nhất theo khóa. */
    Map<Long, Instant> lastActivityByCourse(long userId, Collection<Long> courseIds);

    /** D-61: khóa chưa có enrollment nào của người dùng nhưng có tiến độ ở topic học thử. */
    List<TrialCourse> trialCourses(long userId);
}
