package com.pps.smartenglish.lms.service;

import com.pps.smartenglish.lms.dto.PlayableLesson;
import java.util.function.Predicate;

/** Strategy quyền xem bài: các bean được OR với nhau, chỉ cần một bean cho phép. */
public interface LessonAccessPolicy {

    /** userId null = khách chưa đăng nhập. */
    boolean allows(Long userId, PlayableLesson lesson);

    /** Chuẩn bị quyền cho các bài đã biết thuộc cùng một khóa. */
    default Predicate<PlayableLesson> forCourse(Long userId, long courseId) {
        return lesson -> allows(userId, lesson);
    }
}
