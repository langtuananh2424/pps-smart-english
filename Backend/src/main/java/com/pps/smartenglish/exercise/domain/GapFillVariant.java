package com.pps.smartenglish.exercise.domain;

import java.util.Arrays;

/**
 * Biến thể của GAP_FILL (D-202). Biến thể có layout là Cách B (chỗ trống nằm trong bố cục nhóm); không có layout là Cách A.
 * Riêng DICTATION đổi luật so chữ; các biến thể còn lại chỉ đổi nhãn và hướng dẫn.
 */
public enum GapFillVariant {
    DICTATION("Chép chính tả", null, QuestionFamily.LISTENING, false),
    SENTENCE("Sentence completion", null, QuestionFamily.IELTS, true),
    SUMMARY("Summary completion", LayoutKind.TEXT, QuestionFamily.IELTS, true),
    NOTE("Note completion", LayoutKind.NOTE, QuestionFamily.IELTS, true),
    TABLE("Table completion", LayoutKind.TABLE, QuestionFamily.IELTS, true),
    FLOWCHART("Flow-chart completion", LayoutKind.FLOW, QuestionFamily.IELTS, true),
    FORM("Form completion", LayoutKind.FORM, QuestionFamily.LISTENING, false),
    DIAGRAM("Diagram label completion", LayoutKind.DIAGRAM, QuestionFamily.IELTS, true),
    SHORT("Short-answer questions", null, QuestionFamily.IELTS, true);

    private final String label;
    private final LayoutKind layout;
    private final QuestionFamily family;
    private final boolean ieltsOnly;

    GapFillVariant(String label, LayoutKind layout, QuestionFamily family, boolean ieltsOnly) {
        this.label = label;
        this.layout = layout;
        this.family = family;
        this.ieltsOnly = ieltsOnly;
    }

    public String label() { return label; }

    /** Bố cục nhóm của Cách B; null nếu biến thể chỉ có Cách A. */
    public LayoutKind layout() { return layout; }

    /** Họ thống kê (D-193). */
    public QuestionFamily family() { return family; }

    /** D-161: chỉ dùng trong bộ của khóa IELTS. */
    public boolean ieltsOnly() { return ieltsOnly; }

    /** Cách B bắt buộc (có bố cục riêng) hay Cách A bắt buộc; biến thể null dùng được cả hai. */
    public boolean slotOnly() { return layout != null; }

    public boolean gapsOnly() { return layout == null; }

    public static GapFillVariant fromCode(String code) {
        return code == null ? null : Arrays.stream(values()).filter(v -> v.name().equals(code)).findFirst().orElse(null);
    }

    /** Bố cục của câu Cách B theo biến thể; biến thể null là đoạn văn thường (TEXT). */
    public static LayoutKind layoutOf(String code) {
        GapFillVariant v = fromCode(code);
        return v == null ? LayoutKind.TEXT : v.layout;
    }

    public static boolean isDictation(String code) {
        return DICTATION.name().equals(code);
    }

    public static boolean isIeltsOnly(String code) {
        GapFillVariant v = fromCode(code);
        return v != null && v.ieltsOnly;
    }

    /** Họ thống kê theo biến thể; biến thể null là CHOICE_FILL. */
    public static QuestionFamily familyOf(String code) {
        GapFillVariant v = fromCode(code);
        return v == null ? QuestionFamily.CHOICE_FILL : v.family;
    }
}
