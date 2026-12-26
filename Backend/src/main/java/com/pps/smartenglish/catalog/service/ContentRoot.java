package com.pps.smartenglish.catalog.service;

/** Mục gốc của nhánh nội dung bị xóa; thứ tự là độ sâu trong cây khóa > level > topic > bài > bộ câu hỏi. */
public enum ContentRoot {
    COURSE("courses", "COURSE", "course_not_found"),
    LEVEL("course_levels", "LEVEL", "level_not_found"),
    TOPIC("topics", "TOPIC", "topic_not_found"),
    LESSON("lessons", "LESSON", "lesson_not_found"),
    BANK("question_banks", "BANK", "bank_not_found"),
    FLASHCARD("flashcard_sets", "FLASHCARD_SET", "flashcard_set_not_found");

    public final String table;
    public final String auditType;
    public final String notFoundCode;

    ContentRoot(String table, String auditType, String notFoundCode) {
        this.table = table;
        this.auditType = auditType;
        this.notFoundCode = notFoundCode;
    }

    /** Đường dẫn trong URL xem trước: courses, levels, topics, lessons, banks, flashcard-sets. */
    public static ContentRoot ofPath(String kind) {
        return switch (kind) {
            case "courses" -> COURSE;
            case "levels" -> LEVEL;
            case "topics" -> TOPIC;
            case "lessons" -> LESSON;
            case "banks" -> BANK;
            case "flashcard-sets" -> FLASHCARD;
            default -> null;
        };
    }
}
