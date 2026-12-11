package com.pps.smartenglish.exercise.domain;

import java.util.Arrays;

/**
 * Biến thể của MATCH Cách B (D-202): lựa chọn nằm ở bố cục nhóm. Biến thể null là ghép đáp án chung (OPTIONS).
 * Chỉ đổi nhãn IELTS; MAP đổi bố cục sang ảnh có điểm.
 */
public enum MatchVariant {
    MATCH_INFO("Matching information", LayoutKind.OPTIONS),
    MATCH_HEADINGS("Matching headings", LayoutKind.OPTIONS),
    MATCH_FEATURES("Matching features", LayoutKind.OPTIONS),
    MATCH_ENDINGS("Matching sentence endings", LayoutKind.OPTIONS),
    MATCHING("Matching (Listening)", LayoutKind.OPTIONS),
    MAP("Plan / Map labelling", LayoutKind.MAP);

    private final String label;
    private final LayoutKind layout;

    MatchVariant(String label, LayoutKind layout) {
        this.label = label;
        this.layout = layout;
    }

    public String label() { return label; }

    public LayoutKind layout() { return layout; }

    public static MatchVariant fromCode(String code) {
        return code == null ? null : Arrays.stream(values()).filter(v -> v.name().equals(code)).findFirst().orElse(null);
    }

    /** Bố cục của câu Cách B theo biến thể; biến thể null là danh sách chung (OPTIONS). */
    public static LayoutKind layoutOf(String code) {
        MatchVariant v = fromCode(code);
        return v == null ? LayoutKind.OPTIONS : v.layout;
    }

    /** D-161: mọi biến thể đều chỉ dùng trong bộ của khóa IELTS. */
    public static boolean isIeltsOnly(String code) {
        return fromCode(code) != null;
    }

    /** Họ thống kê (D-193): có biến thể là IELTS, null là CHOICE_FILL. */
    public static QuestionFamily familyOf(String code) {
        return fromCode(code) == null ? QuestionFamily.CHOICE_FILL : QuestionFamily.IELTS;
    }
}
