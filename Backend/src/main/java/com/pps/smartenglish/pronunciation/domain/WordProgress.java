package com.pps.smartenglish.pronunciation.domain;

/** Tiến độ luyện một từ của một học viên (bảng word_pronunciation_progress). */
public record WordProgress(int bestScore, int attempts) {}
