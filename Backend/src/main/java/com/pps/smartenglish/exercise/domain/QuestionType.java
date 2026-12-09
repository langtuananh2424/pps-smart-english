package com.pps.smartenglish.exercise.domain;

/** Giá trị questions.type (FR-EX-01, FR-EX-02). */
public enum QuestionType {
    CONNECTIVE_MCQ("Trắc nghiệm từ nối", null, QuestionFamily.CONNECTIVE),
    CONNECTIVE_MATCH("Ghép hai vế bằng từ nối", null, QuestionFamily.CONNECTIVE),
    CONNECTIVE_CLOZE("Điền từ nối vào đoạn văn", null, QuestionFamily.CONNECTIVE),
    CONNECTIVE_REWRITE("Viết lại câu với từ nối", null, QuestionFamily.CONNECTIVE),
    GRAMMAR_IDENTIFY("Nhận diện cấu trúc", null, QuestionFamily.GRAMMAR),
    GRAMMAR_SPOT_FIX("Tìm và sửa lỗi", null, QuestionFamily.GRAMMAR),
    GRAMMAR_BUILD("Xếp khối thành câu", null, QuestionFamily.GRAMMAR),
    GRAMMAR_REWRITE("Viết lại câu theo cấu trúc", null, QuestionFamily.GRAMMAR),
    WRITING("Viết tự luận", null, QuestionFamily.WRITING),
    SPEAKING("Luyện nói", null, QuestionFamily.SPEAKING),
    // Kiểu chấm mới (FR-EX-04, FR-EX-05): dạng hiển thị khác nhau dùng chung các kiểu này.
    CHOICE_MULTI("Trắc nghiệm nhiều đáp án", null, QuestionFamily.CHOICE_FILL),
    TRUE_FALSE("Đúng / Sai", null, QuestionFamily.CHOICE_FILL),
    FILL_TEXT("Gõ đáp án vào chỗ trống", null, QuestionFamily.CHOICE_FILL),
    WORD_BANK("Chọn từ trong hộp từ", null, QuestionFamily.CHOICE_FILL),
    MATCH_OPTIONS("Chọn đáp án từ danh sách chung", null, QuestionFamily.CHOICE_FILL),
    // D-154: Luyện tập PPS (Figma 10.11, 10.34, 10.22).
    LETTER_ORDER("Sắp xếp chữ cái thành từ", null, QuestionFamily.VOCABULARY),
    DICTATION("Chép chính tả", null, QuestionFamily.LISTENING),
    LISTEN_FORM("Nghe và điền phiếu", null, QuestionFamily.LISTENING),
    // D-154 mục 4 (Figma 10.23): nghe audio mẫu của nhóm rồi nộp tệp audio, chấm như SPEAKING.
    LISTEN_RECORD("Nghe rồi ghi âm câu trả lời", null, QuestionFamily.SPEAKING),
    // D-157: mỗi dạng IELTS Reading/Listening một kiểu; phần dùng chung nằm ở question_groups.layout.
    IELTS_TFNG("True / False / Not Given", "True / False / Not Given", QuestionFamily.IELTS),
    IELTS_YNNG("Yes / No / Not Given", "Yes / No / Not Given", QuestionFamily.IELTS),
    IELTS_MATCH_INFO("Nối thông tin với đoạn", "Matching information", QuestionFamily.IELTS),
    IELTS_MATCH_HEADINGS("Nối tiêu đề với đoạn", "Matching headings", QuestionFamily.IELTS),
    IELTS_MATCH_FEATURES("Nối đặc điểm", "Matching features", QuestionFamily.IELTS),
    IELTS_MATCH_ENDINGS("Nối nửa câu", "Matching sentence endings", QuestionFamily.IELTS),
    IELTS_MATCHING("Nối đáp án", "Matching (Listening)", QuestionFamily.IELTS),
    IELTS_SENTENCE("Hoàn thành câu", "Sentence completion", QuestionFamily.IELTS),
    IELTS_SUMMARY("Hoàn thành đoạn tóm tắt", "Summary completion (gõ chữ)", QuestionFamily.IELTS),
    IELTS_SUMMARY_BANK("Điền tóm tắt từ hộp từ", "Summary completion (hộp từ)", QuestionFamily.IELTS),
    IELTS_NOTE("Hoàn thành ghi chú", "Note completion", QuestionFamily.IELTS),
    IELTS_TABLE("Hoàn thành bảng", "Table completion", QuestionFamily.IELTS),
    IELTS_FLOWCHART("Hoàn thành sơ đồ khối", "Flow-chart completion", QuestionFamily.IELTS),
    IELTS_FORM("Hoàn thành phiếu", "Form completion", QuestionFamily.IELTS),
    IELTS_DIAGRAM("Gắn nhãn sơ đồ", "Diagram label completion", QuestionFamily.IELTS),
    IELTS_MAP("Gắn nhãn bản đồ", "Plan / Map labelling", QuestionFamily.IELTS),
    IELTS_SHORT("Trả lời ngắn", "Short-answer questions", QuestionFamily.IELTS),
    // D-159 (Figma 10.32, 11.32): quiz sau video từ nối, nhóm có video.
    VIDEO_CONNECTIVE("Video từ kết nối", null, QuestionFamily.CONNECTIVE),
    // D-154 mục 5, D-158 (Figma 10.28–10.31): Video phản xạ, mỗi câu là một mốc 'at' trong video của nhóm, chấm như Nói.
    VIDEO_SHORT("Video phản xạ · Câu ngắn", null, QuestionFamily.SPEAKING),
    VIDEO_CUE("Video phản xạ · Cue card", null, QuestionFamily.SPEAKING),
    VIDEO_DISCUSS("Video phản xạ · Thảo luận", null, QuestionFamily.SPEAKING),
    VIDEO_PICTURE("Video phản xạ · Tả tranh", null, QuestionFamily.SPEAKING),
    // D-192: trắc nghiệm thường (câu nghe, đọc hiểu...); CONNECTIVE_MCQ chỉ cho trắc nghiệm từ nối. Cuối enum để thứ tự template cũ giữ nguyên.
    MCQ("Trắc nghiệm một đáp án", null, QuestionFamily.CHOICE_FILL),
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

    /** Bố cục nhóm mà dạng này cần; null = không cần layout. */
    public LayoutKind layoutKind() {
        return switch (this) {
            case IELTS_MATCH_INFO, IELTS_MATCH_HEADINGS, IELTS_MATCH_FEATURES, IELTS_MATCH_ENDINGS, IELTS_MATCHING -> LayoutKind.OPTIONS;
            case IELTS_SUMMARY -> LayoutKind.TEXT;
            case IELTS_SUMMARY_BANK -> LayoutKind.TEXT_BANK;
            case IELTS_NOTE -> LayoutKind.NOTE;
            case IELTS_TABLE -> LayoutKind.TABLE;
            case IELTS_FLOWCHART -> LayoutKind.FLOW;
            case IELTS_FORM, LISTEN_FORM -> LayoutKind.FORM;
            case IELTS_DIAGRAM -> LayoutKind.DIAGRAM;
            case IELTS_MAP -> LayoutKind.MAP;
            default -> null;
        };
    }

    /** Dạng nghe chép/điền phiếu/nộp bản ghi: nhóm bắt buộc có audio. */
    public boolean needsAudio() {
        return this == DICTATION || this == LISTEN_FORM || this == LISTEN_RECORD;
    }

    /** Quiz sau video: nhóm bắt buộc có video (D-156, D-159). */
    public boolean needsVideo() {
        return this == VIDEO_CONNECTIVE;
    }

    /** Nhóm bắt buộc có video: quiz sau video hoặc Video phản xạ. */
    public boolean needsGroupVideo() {
        return needsVideo() || isVideoReflex();
    }

    /** Phụ thuộc nhóm (bài đọc, audio, layout) nên không đưa vào Luyện thêm vì lượt đó không mang nhóm. */
    public boolean groupBound() {
        return name().startsWith("IELTS_") || needsAudio() || needsGroupVideo();
    }

    /** Đáp án nằm ở question_choices (is_correct) thay vì answer_key. */
    public boolean usesChoices() {
        return this == CONNECTIVE_MCQ || this == MCQ || this == CHOICE_MULTI || this == VIDEO_CONNECTIVE;
    }
}
