package com.pps.smartenglish.ai.reflexclip;

import java.util.List;

/** D-248: ai cần câu Clip phản xạ của lượt nhưng không phụ thuộc ngược vào exercise; exercise cài đặt. */
public interface ReflexClipQuestionSource {

    /** maxSeconds đã áp mặc định theo cấu hình; sampleAnswer, hint có thể null. */
    record ClipQuestion(long id, String prompt, String sampleAnswer, String hint, double at, int maxSeconds) {}

    /** Câu Clip phản xạ còn hiệu lực của bộ trong lượt, theo mốc tăng dần; lượt không tồn tại hoặc bộ không có câu loại này thì rỗng. */
    List<ClipQuestion> questions(long attemptId);
}
