package com.pps.smartenglish.catalog.api;

/** So chữ học viên gõ theo cùng luật với bài tự chấm (module exercise cài đặt, tránh phụ thuộc hai chiều). */
public interface AnswerTextMatcher {

    boolean matches(String given, Iterable<String> accepted);
}
