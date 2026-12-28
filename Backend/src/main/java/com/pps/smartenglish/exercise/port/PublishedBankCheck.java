package com.pps.smartenglish.exercise.port;

/** exercise ghi nội dung bộ câu hỏi nhưng luật xuất bản đề đầu vào thuộc placement: placement cài đặt cổng này. */
public interface PublishedBankCheck {

    /** Gọi cuối mỗi thao tác ghi, khi đã khóa dòng bộ. Đề đang xuất bản mà không còn đạt luật xuất bản thì ném lỗi để rollback. */
    void requireStillPublishable(long bankId);
}
