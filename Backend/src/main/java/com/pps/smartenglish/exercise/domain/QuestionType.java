package com.pps.smartenglish.exercise.domain;

import com.fasterxml.jackson.databind.JsonNode;

/** Giá trị questions.type (FR-EX-01, FR-EX-02). */
public enum QuestionType {
    CONNECTIVE_MATCH("Ghép hai vế bằng từ nối", null, QuestionFamily.CONNECTIVE),
    CONNECTIVE_REWRITE("Viết lại câu với từ nối", null, QuestionFamily.CONNECTIVE),
    GRAMMAR_IDENTIFY("Nhận diện cấu trúc", null, QuestionFamily.GRAMMAR),
    GRAMMAR_SPOT_FIX("Tìm và sửa lỗi", null, QuestionFamily.GRAMMAR),
    GRAMMAR_BUILD("Xếp khối thành câu", null, QuestionFamily.GRAMMAR),
    GRAMMAR_REWRITE("Viết lại câu theo cấu trúc", null, QuestionFamily.GRAMMAR),
    WRITING("Viết tự luận", null, QuestionFamily.WRITING),
    SPEAKING("Luyện nói", null, QuestionFamily.SPEAKING),
    // Kiểu chấm mới (FR-EX-04, FR-EX-05): dạng hiển thị khác nhau dùng chung các kiểu này.
    CHOICE_ONE("Trắc nghiệm một đáp án", null, QuestionFamily.CHOICE_FILL),
    CHOICE_MANY("Trắc nghiệm nhiều đáp án", null, QuestionFamily.CHOICE_FILL),
    TRUE_FALSE("Đúng / Sai", null, QuestionFamily.CHOICE_FILL),
    // D-202: điền chỗ trống (gõ, chọn trong danh sách, chọn từ hộp); biến thể xem GapFillVariant.
    GAP_FILL("Điền chỗ trống", null, QuestionFamily.CHOICE_FILL),
    MATCH_OPTIONS("Chọn đáp án từ danh sách chung", null, QuestionFamily.CHOICE_FILL),
    // D-154: Luyện tập PPS (Figma 10.11).
    LETTER_ORDER("Sắp xếp chữ cái thành từ", null, QuestionFamily.VOCABULARY),
    // D-154 mục 4 (Figma 10.23): nghe audio mẫu của nhóm rồi nộp tệp audio, chấm như SPEAKING.
    LISTEN_RECORD("Nghe rồi ghi âm câu trả lời", null, QuestionFamily.SPEAKING),
    // D-157: mỗi dạng IELTS Reading/Listening một kiểu; phần dùng chung nằm ở question_groups.layout.
    IELTS_MATCH_INFO("Nối thông tin với đoạn", "Matching information", QuestionFamily.IELTS),
    IELTS_MATCH_HEADINGS("Nối tiêu đề với đoạn", "Matching headings", QuestionFamily.IELTS),
    IELTS_MATCH_FEATURES("Nối đặc điểm", "Matching features", QuestionFamily.IELTS),
    IELTS_MATCH_ENDINGS("Nối nửa câu", "Matching sentence endings", QuestionFamily.IELTS),
    IELTS_MATCHING("Nối đáp án", "Matching (Listening)", QuestionFamily.IELTS),
    IELTS_MAP("Gắn nhãn bản đồ", "Plan / Map labelling", QuestionFamily.IELTS),
    // D-154 mục 5, D-158 (Figma 10.28–10.31): Video phản xạ, mỗi câu là một mốc 'at' trong video của nhóm, chấm như Nói.
    VIDEO_SHORT("Video phản xạ · Câu ngắn", null, QuestionFamily.SPEAKING),
    VIDEO_CUE("Video phản xạ · Cue card", null, QuestionFamily.SPEAKING),
    VIDEO_DISCUSS("Video phản xạ · Thảo luận", null, QuestionFamily.SPEAKING),
    VIDEO_PICTURE("Video phản xạ · Tả tranh", null, QuestionFamily.SPEAKING),
    // D-183, D-197 (FR-AI-03, #28): câu của bộ luyện phản xạ nói; máy phát câu hỏi, học viên trả lời ngay, engine chấm nền.
    SPEAKING_REFLEX("Phản xạ nói", null, QuestionFamily.SPEAKING);

    public static final int MAX_LETTER_ORDER_LETTERS = 30;

    private final String label;
    private final String ieltsName;
    private final QuestionFamily family;

    QuestionType(String label, String ieltsName, QuestionFamily family) {
        this.label = label;
        this.ieltsName = ieltsName;
        this.family = family;
    }

    /** Nhãn chuẩn tiếng Việt dùng chung cho học viên, CMS, sheet import và thông báo lỗi (D-193). */
    public String label() {
        return label;
    }

    /** Tên gốc tiếng Anh của dạng IELTS; null với dạng khác. */
    public String ieltsName() {
        return ieltsName;
    }

    public QuestionFamily family() {
        return family;
    }

    /** Họ thống kê theo biến thể (D-193): chỉ GAP_FILL đổi họ theo biến thể. */
    public QuestionFamily family(String variant) {
        return this == GAP_FILL ? GapFillVariant.familyOf(variant) : family;
    }

    /** Chấm lại bài cũ chỉ cho dạng có đáp án: WRITING chấm theo phiên riêng, các dạng nói chưa có. */
    public boolean regradable() {
        return this != WRITING && !isSpeakingLike();
    }

    /** Video phản xạ: câu nói theo mốc video của nhóm (VIDEO_SHORT có thêm bước Viết trước). */
    public boolean isVideoReflex() {
        return this == VIDEO_SHORT || this == VIDEO_CUE || this == VIDEO_DISCUSS || this == VIDEO_PICTURE;
    }

    /** Câu chấm bằng bản ghi Nói gắn lượt (D-145): Nói, nghe rồi nộp bản ghi, Video phản xạ, phản xạ nói. */
    public boolean isSpeakingLike() {
        return this == SPEAKING || this == LISTEN_RECORD || this == SPEAKING_REFLEX || isVideoReflex();
    }

    /** Bố cục nhóm mà dạng này cần; null = không cần layout. GAP_FILL xem layoutKind(payload, variant). */
    public LayoutKind layoutKind() {
        return switch (this) {
            case IELTS_MATCH_INFO, IELTS_MATCH_HEADINGS, IELTS_MATCH_FEATURES, IELTS_MATCH_ENDINGS, IELTS_MATCHING -> LayoutKind.OPTIONS;
            case IELTS_MAP -> LayoutKind.MAP;
            default -> null;
        };
    }

    /** GAP_FILL Cách B (payload có slot) cần bố cục theo biến thể; Cách A không cần. */
    public LayoutKind layoutKind(JsonNode payload, String variant) {
        if (this != GAP_FILL) {
            return layoutKind();
        }
        return payload != null && payload.has("slot") ? GapFillVariant.layoutOf(variant) : null;
    }

    /** Dạng nghe chép/nộp bản ghi: nhóm bắt buộc có audio. */
    public boolean needsAudio(String variant) {
        return this == LISTEN_RECORD || (this == GAP_FILL && GapFillVariant.isDictation(variant));
    }

    /** Video phản xạ bắt buộc thuộc nhóm có video. */
    public boolean needsGroupVideo() {
        return isVideoReflex();
    }

    /** Phụ thuộc nhóm (bài đọc, audio, layout) nên không đưa vào Luyện thêm vì lượt đó không mang nhóm. */
    public boolean groupBound(String variant) {
        return name().startsWith("IELTS_") || needsAudio(variant) || needsGroupVideo()
                || (this == TRUE_FALSE && ("TFNG".equals(variant) || "YNNG".equals(variant)))
                || (this == GAP_FILL && GapFillVariant.isIeltsOnly(variant));
    }

    /** Đáp án nằm ở question_choices (is_correct) thay vì answer_key. */
    public boolean usesChoices() {
        return this == CHOICE_ONE || this == CHOICE_MANY;
    }
}
