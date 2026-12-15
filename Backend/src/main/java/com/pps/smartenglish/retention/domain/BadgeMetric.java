package com.pps.smartenglish.retention.domain;

/** HV-GAME-07: chỉ số dùng để xét huy hiệu. Mỗi giá trị có một BadgeMetricSource tính từ dữ liệu học đã có. */
public enum BadgeMetric {
    /** Chuỗi ngày học dài nhất từng đạt (đứt chuỗi không mất huy hiệu). */
    STREAK_BEST,
    /** Số bài giảng đã xem xong. */
    LESSONS,
    /** Số Topic đã xem xong mọi bài giảng đang phát hành (cùng quy tắc DONE của lộ trình). */
    TOPICS,
    /** Số bộ bài tập đã nộp lần đầu (mỗi bộ tính một lần, cùng nguồn XP bài tập). */
    EXERCISES,
    /** Số bộ bài tập có ít nhất một lượt đạt điểm tuyệt đối. */
    PERFECT_SCORES
}
