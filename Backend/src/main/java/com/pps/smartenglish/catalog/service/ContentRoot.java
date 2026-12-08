package com.pps.smartenglish.catalog.service;

/** Mục gốc của nhánh nội dung bị xóa; thứ tự là độ sâu trong cây khóa > level > topic > bài > bộ câu hỏi. */
public enum ContentRoot {
    COURSE("courses", "COURSE", "course_not_found", "Không tìm thấy khóa học"),
    LEVEL("course_levels", "LEVEL", "level_not_found", "Không tìm thấy level"),
    TOPIC("topics", "TOPIC", "topic_not_found", "Không tìm thấy topic"),
    LESSON("lessons", "LESSON", "lesson_not_found", "Không tìm thấy bài học"),
    BANK("question_banks", "BANK", "bank_not_found", "Không tìm thấy bộ câu hỏi");

    public final String table;
    public final String auditType;
    public final String notFoundCode;
    public final String notFoundMessage;

    ContentRoot(String table, String auditType, String notFoundCode, String notFoundMessage) {
        this.table = table;
        this.auditType = auditType;
        this.notFoundCode = notFoundCode;
        this.notFoundMessage = notFoundMessage;
    }

    /** Đường dẫn trong URL xem trước: courses, levels, topics, lessons, banks. */
    public static ContentRoot ofPath(String kind) {
        return switch (kind) {
            case "courses" -> COURSE;
            case "levels" -> LEVEL;
            case "topics" -> TOPIC;
            case "lessons" -> LESSON;
            case "banks" -> BANK;
            default -> null;
        };
    }
}
