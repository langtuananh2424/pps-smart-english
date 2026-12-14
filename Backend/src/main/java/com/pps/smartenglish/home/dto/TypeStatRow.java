package com.pps.smartenglish.home.dto;

/** Số câu theo (khóa, dạng, biến thể): đã nộp/đúng hoặc số câu hiển thị tùy truy vấn. */
public record TypeStatRow(Long courseId, String type, String variant, long total, long correct) {}
