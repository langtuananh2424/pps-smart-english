package com.pps.smartenglish.shared.event;

/** Học viên đã lật hết bộ thẻ từ (có thể phát lại ở lần ghi sau). */
public record FlashcardSetCompleted(long userId, long setId) {}
