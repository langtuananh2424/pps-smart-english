package com.pps.smartenglish.shared.event;

/** Học viên làm xong một phiên luyện từ thẻ từ (FR-LMS-08); phiên bỏ qua hết câu thì không phát. */
public record VocabPracticeCompleted(long userId, long setId) {}
