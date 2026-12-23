package com.pps.smartenglish.exercise.api;

import java.time.Duration;
import java.util.List;

/** Nhóm câu (bài đọc, phần nghe dùng chung) của một bộ cho module khác; không bao giờ trả script. */
public interface QuestionGroupReader {

    /** audioUrl là link ký sống đúng audioTtl; null khi nhóm không có audio sẵn sàng. */
    record Group(Long id, String title, String instruction, String passageHtml, int sortOrder, Integer audioDurationMs,
                 String audioUrl, Long partId) {}

    List<Group> ofBank(long bankId, Duration audioTtl);

    /** Tên (hoặc #id) các nhóm có video hay bố cục riêng, thứ mà màn làm bài đơn giản không vẽ được. */
    List<String> withVideoOrLayout(long bankId);
}
