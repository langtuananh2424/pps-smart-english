package com.pps.smartenglish.exercise.api;

/** Số câu theo (khóa, dạng, biến thể): đã nộp/đúng hoặc số câu hiển thị tùy truy vấn. */
public record TypeCount(Long courseId, String type, String variant, long total, long correct) {}
