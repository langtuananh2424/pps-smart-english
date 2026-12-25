package com.pps.smartenglish.exercise.api;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Duration;
import java.util.List;

/** Nhóm câu (bài đọc, phần nghe dùng chung) của một bộ cho module khác; không bao giờ trả script. */
public interface QuestionGroupReader {

    /** audioUrl và link ảnh sống đúng linkTtl; audioUrl null khi nhóm không có audio sẵn sàng. layout null khi không có. */
    record Group(Long id, String title, String instruction, String passageHtml, int sortOrder, Integer audioDurationMs,
                 String audioUrl, Long partId, JsonNode layout) {}

    List<Group> ofBank(long bankId, Duration linkTtl);

    /** Tên (hoặc #id) các nhóm có video, thứ mà màn làm bài đầu vào không phát được. */
    List<String> withVideo(long bankId);

    /** Ô trống trong bố cục chưa có câu còn hiệu lực gắn vào, dạng "Tên nhóm: q2, q3"; rỗng khi đủ. */
    List<String> unboundSlots(long bankId);
}
