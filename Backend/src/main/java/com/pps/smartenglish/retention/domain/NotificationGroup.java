package com.pps.smartenglish.retention.domain;

public enum NotificationGroup {
    REMINDERS("Nhắc học, chuỗi ngày và bài đến hạn"),
    GRADING("Kết quả chấm và nhận xét"),
    CLASS("Xếp lớp và thay đổi lịch"),
    SUPPORT("Đơn hàng và hỗ trợ");

    private final String label;

    NotificationGroup(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    public static NotificationGroup of(Notification.Type type) {
        return switch (type) {
            case STREAK_REMINDER, ASSIGNMENT_NEW, ASSIGNMENT_DUE -> REMINDERS;
            case WRITING_GRADED, EXERCISE_GRADED, ASSIGNMENT_GRADED -> GRADING;
            case CLASS_ASSIGNED, CLASS_TRANSFERRED, SESSION_CHANGED, SESSION_REMINDER -> CLASS;
            case TICKET_REPLY -> SUPPORT;
        };
    }
}
