package com.pps.smartenglish.exercise.domain;

import com.fasterxml.jackson.databind.JsonNode;

/** Giá trị questions.type (FR-EX-01, FR-EX-02). */
public enum QuestionType {
    // D-202: viết lại câu (từ nối = thẻ CONNECTIVE, cấu trúc = thẻ GRAMMAR), chọn trong câu, sửa lỗi, sắp xếp khối hoặc chữ cái; không có biến thể.
    REWRITE("Viết lại câu", null, QuestionFamily.GRAMMAR),
    PICK_IN_TEXT("Chọn trong câu", null, QuestionFamily.GRAMMAR),
    FIX_ERROR("Sửa lỗi", null, QuestionFamily.GRAMMAR),
    ORDER("Sắp xếp", null, QuestionFamily.GRAMMAR),
    WRITING("Viết tự luận", null, QuestionFamily.WRITING),
    // D-202: nói tự do (part 1-3), nghe rồi ghi âm, Video phản xạ; biến thể xem SpeakingVariant.
    SPEAKING("Luyện nói", null, QuestionFamily.SPEAKING),
    // Kiểu chấm mới (FR-EX-04, FR-EX-05): dạng hiển thị khác nhau dùng chung các kiểu này.
    CHOICE_ONE("Trắc nghiệm một đáp án", null, QuestionFamily.CHOICE_FILL),
    CHOICE_MANY("Trắc nghiệm nhiều đáp án", null, QuestionFamily.CHOICE_FILL),
    TRUE_FALSE("Đúng / Sai", null, QuestionFamily.CHOICE_FILL),
    // D-202: điền chỗ trống (gõ, chọn trong danh sách, chọn từ hộp); biến thể xem GapFillVariant.
    GAP_FILL("Điền chỗ trống", null, QuestionFamily.CHOICE_FILL),
    // D-202: ghép với danh sách chung; Cách A (payload.items) hoặc Cách B (payload.item, danh sách ở bố cục nhóm), biến thể xem MatchVariant.
    MATCH("Nối cặp", null, QuestionFamily.CHOICE_FILL),
    // D-183, D-197 (FR-AI-03, #28): câu của bộ luyện phản xạ nói; máy phát câu hỏi, học viên trả lời ngay, engine chấm nền.
    SPEAKING_REFLEX("Phản xạ nói", null, QuestionFamily.SPEAKING),
    // D-240 (FR-AI-05): đọc to một từ, máy khách chấm phát âm trên thiết bị và gửi điểm; máy chủ quyết đúng/sai theo ngưỡng.
    PRONOUNCE_WORD("Đọc to từ", null, QuestionFamily.VOCABULARY),
    // D-248: câu của Clip phản xạ ba bước (viết dạng chat, tập nói, nói theo clip); mốc dừng ở video của nhóm, chấm cả clip.
    REFLEX_CLIP("Clip phản xạ", null, QuestionFamily.SPEAKING);

    public static final int MAX_ORDER_UNITS = 30;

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

    /** Dạng có biến thể (D-202): TRUE_FALSE, GAP_FILL, MATCH, SPEAKING. */
    public boolean hasVariants() {
        return this == TRUE_FALSE || this == GAP_FILL || this == MATCH || this == SPEAKING;
    }

    /** Họ thống kê theo biến thể (D-193): GAP_FILL và MATCH đổi họ theo biến thể. */
    public QuestionFamily family(String variant) {
        return switch (this) {
            case GAP_FILL -> GapFillVariant.familyOf(variant);
            case MATCH -> MatchVariant.familyOf(variant);
            default -> family;
        };
    }

    /**
     * Chấm lại bài cũ chỉ cho dạng có đáp án: WRITING chấm theo phiên riêng, các dạng nói chưa có. PRONOUNCE_WORD: điểm đã chấm theo
     * chuỗi âm lúc học viên đọc, đổi chuỗi âm thì bản ghi cũ không còn khớp nên không chấm lại (D-240).
     */
    public boolean regradable() {
        return this != WRITING && this != PRONOUNCE_WORD && !isSpeakingLike();
    }

    /** D-240: điểm do máy khách tính; D-248: Clip phản xạ là bài luyện ba bước. Chỉ dùng ở bộ luyện tập, không ở bộ chế độ thi hay đề đầu vào. */
    public boolean practiceOnly() {
        return this == PRONOUNCE_WORD || this == REFLEX_CLIP;
    }

    /** Video phản xạ: câu nói theo mốc video của nhóm (VIDEO_SHORT có thêm bước Viết trước). */
    public boolean isVideoReflex(String variant) {
        return this == SPEAKING && SpeakingVariant.isVideo(variant);
    }

    /** Câu chấm bằng bản ghi Nói gắn lượt (D-145): Nói (mọi biến thể), phản xạ nói, Clip phản xạ (D-248). */
    public boolean isSpeakingLike() {
        return this == SPEAKING || this == SPEAKING_REFLEX || this == REFLEX_CLIP;
    }

    /** Nhãn hiển thị theo biến thể: câu nói có biến thể lấy nhãn của biến thể (thông báo lỗi phải gọi đúng tên dạng). */
    public String label(String variant) {
        SpeakingVariant v = this == SPEAKING ? SpeakingVariant.fromCode(variant) : null;
        return v == null ? label : v.label();
    }

    /** Bố cục nhóm mà câu cần; null = không cần. GAP_FILL Cách B (payload.slot) theo biến thể, MATCH Cách B (payload.item) OPTIONS hoặc MAP. */
    public LayoutKind layoutKind(JsonNode payload, String variant) {
        if (payload == null) {
            return null;
        }
        return switch (this) {
            case GAP_FILL -> payload.has("slot") ? GapFillVariant.layoutOf(variant) : null;
            case MATCH -> payload.has("item") ? MatchVariant.layoutOf(variant) : null;
            default -> null;
        };
    }

    /** Dạng nghe chép/nộp bản ghi: nhóm bắt buộc có audio. */
    public boolean needsAudio(String variant) {
        return (this == SPEAKING && SpeakingVariant.isAfterAudio(variant)) || (this == GAP_FILL && GapFillVariant.isDictation(variant));
    }

    /** Video phản xạ và Clip phản xạ (D-248) bắt buộc thuộc nhóm có video. */
    public boolean needsGroupVideo(String variant) {
        return isVideoReflex(variant) || this == REFLEX_CLIP;
    }

    /** Phụ thuộc nhóm (bài đọc, audio, layout) nên không đưa vào Luyện thêm vì lượt đó không mang nhóm. */
    public boolean groupBound(String variant) {
        return needsAudio(variant) || needsGroupVideo(variant)
                || (this == TRUE_FALSE && ("TFNG".equals(variant) || "YNNG".equals(variant)))
                || (this == GAP_FILL && GapFillVariant.isIeltsOnly(variant))
                || (this == MATCH && MatchVariant.isIeltsOnly(variant));
    }

    /** Đáp án nằm ở question_choices (is_correct) thay vì answer_key. */
    public boolean usesChoices() {
        return this == CHOICE_ONE || this == CHOICE_MANY;
    }
}
