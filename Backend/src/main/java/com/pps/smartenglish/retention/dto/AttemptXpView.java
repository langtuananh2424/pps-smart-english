package com.pps.smartenglish.retention.dto;

import java.util.List;

/**
 * XP một lượt làm bài vừa sinh ra (FR-RET-02, HV-GAME-01). items rỗng khi lượt không được cộng gì, ví dụ bộ đã nhận XP
 * ở lượt trước. highScorePercent: ngưỡng thưởng điểm cao đang cấu hình, để giao diện ghi đúng lý do.
 */
public record AttemptXpView(List<Item> items, int total, int highScorePercent) {

    /** source: EXERCISE (nộp bài lần đầu cho bộ), EXERCISE_HIGH (đạt từ ngưỡng điểm cao). */
    public record Item(String source, int xp) {}
}
