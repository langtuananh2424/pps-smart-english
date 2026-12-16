package com.pps.smartenglish.exercise.dto;

import java.time.Instant;

/** FR-ADM-02: tìm bộ câu hỏi của khóa học trên toàn bộ CMS (không cần chọn khóa/topic trước). */
public final class BankSearchDtos {

    private BankSearchDtos() {}

    /** mode: PRACTICE|EXAM (chế độ làm bài); purpose luôn COURSE vì chỉ bộ nằm trong topic mới có khóa. */
    public record BankSearchItem(Long id, String title, String mode, String purpose, boolean isTrial, String status, long questionCount,
                                 Long courseId, String courseTitle, Long topicId, String topicTitle, Instant updatedAt) {}

    /** FR-ADM-02 (D-213): số bộ của một topic; draft là số bộ nháp trong total. Topic chưa có bộ không xuất hiện. */
    public record BankTopicCount(Long courseId, Long topicId, long total, long draft) {}
}
