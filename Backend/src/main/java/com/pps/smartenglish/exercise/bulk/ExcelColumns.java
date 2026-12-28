package com.pps.smartenglish.exercise.bulk;

import java.util.List;

/**
 * Cột chung của mẫu Excel mới (bulk-import-spec 6.1, PR 7c). Sheet câu: khóa, nhóm, thứ tự, đề ở đầu; cột riêng của dạng ở giữa;
 * biến thể, giải thích, thẻ, kỹ năng, media và "Dữ liệu (JSON)" ở cuối. Sheet Phần và Nhóm có cùng bộ cột (Phần là nhóm cấp trên),
 * Nhóm thêm cột Phần.
 */
final class ExcelColumns {

    private ExcelColumns() {}

    static final String KEY = "Khóa câu";
    static final String GROUP = "Nhóm";
    static final String ORDER = "Thứ tự";
    static final String PROMPT = "Đề";
    static final String VARIANT = "Biến thể";
    static final String EXPLAIN = "Giải thích";
    static final String TAGS = "Thẻ";
    static final String TOPIC_TAGS = "Thẻ chủ đề";
    static final String SKILL = "Kỹ năng";
    static final String MEDIA = "Media";
    /** Đề, lựa chọn, đáp án dạng gói JSON; có thì thay mọi cột riêng của dạng (câu đặc biệt mà cột riêng không diễn tả được). */
    static final String DATA = "Dữ liệu (JSON)";

    static final List<String> HEAD = List.of(KEY, GROUP, ORDER, PROMPT);
    static final List<String> TAIL = List.of(VARIANT, EXPLAIN, TAGS, TOPIC_TAGS, SKILL, MEDIA, DATA);

    static final List<String> HEAD_NOTES = List.of(
            KEY + " (tùy chọn): mã ổn định của câu, chữ, số, . _ - (tối đa 64 ký tự), duy nhất trong bộ. Nhập lại cùng khóa thì cập nhật câu; "
                    + "để trống thì luôn tạo câu mới",
            GROUP + " (tùy chọn): khóa của Nhóm hoặc Phần chứa câu (sheet Nhóm, Phần, hoặc đã có trong bộ)",
            ORDER + " (tùy chọn): số thứ tự của câu; để trống thì xếp cuối bộ",
            PROMPT + ": đề câu; ô có thẻ HTML được làm sạch như khi soạn tay");
    static final List<String> TAIL_NOTES = List.of(
            VARIANT + " (tùy chọn): mã biến thể của dạng (question-type-standard), để trống nếu không có",
            EXPLAIN + " (tùy chọn): hiện sau khi học viên nộp bài",
            TAGS + " (tùy chọn): mã yếu tố ngữ pháp, ngăn bằng dấu phẩy (vd PASSIVE, INVERSION)",
            TOPIC_TAGS + " (tùy chọn): Từ nối, Ngữ pháp; ngăn bằng dấu phẩy",
            SKILL + " (tùy chọn): LISTENING (Nghe), READING (Đọc) hoặc GRAMMAR (Ngữ pháp); chỉ cho câu tự chấm trong bộ thi khóa, "
                    + "bắt buộc với đề đầu vào và khi bộ đã có bảng band",
            MEDIA + " (tùy chọn): ảnh của câu, mỗi ảnh một dòng trong ô dạng mã|vai trò|cỡ|mô tả, vd M58|DIAGRAM|MD|Sơ đồ; "
                    + "thay mã bằng tên file cũng được, vd hinh/so-do.png|DIAGRAM|MD|Sơ đồ, rồi chọn file hoặc thư mục khi nhập (vai trò INLINE hoặc DIAGRAM, cỡ SM, MD, LG, FULL)",
            DATA + " (tùy chọn, nâng cao): {\"payload\", \"answerKey\", \"choices\", \"instruction\", \"transcriptExcerpt\"} theo gói "
                    + "pps-bank/1; có thì bỏ qua các cột riêng của dạng. File xuất dùng cột này cho câu mà cột riêng không diễn tả được");

    // ---- Phần, Nhóm ----

    static final String G_KEY = "Khóa";
    static final String G_PART = "Phần";
    static final String TITLE = "Tên";
    static final String INSTRUCTION = "Đề nhóm";
    static final String PASSAGE = "Bài đọc";
    static final String TRANSCRIPT = "Lời thoại";
    static final String AUDIO = "Audio";
    static final String PLAY_LIMIT = "Số lần nghe";
    static final String VIDEO = "Video";
    static final String YOUTUBE = "YouTube";
    static final String VIDEO_SEC = "Thời lượng video (giây)";
    static final String LAYOUT = "Bố cục (JSON)";
    static final String G_ORDER = "Thứ tự";

    static List<String> groupColumns(boolean part) {
        return part ? List.of(G_KEY, TITLE, INSTRUCTION, PASSAGE, TRANSCRIPT, AUDIO, PLAY_LIMIT, VIDEO, YOUTUBE, VIDEO_SEC, LAYOUT, G_ORDER)
                : List.of(G_KEY, G_PART, TITLE, INSTRUCTION, PASSAGE, TRANSCRIPT, AUDIO, PLAY_LIMIT, VIDEO, YOUTUBE, VIDEO_SEC, LAYOUT, G_ORDER);
    }

    static final List<String> GROUP_NOTES = List.of(
            G_KEY + ": bắt buộc, chữ, số, . _ - (tối đa 64 ký tự); Phần và Nhóm dùng chung không gian khóa",
            G_PART + " (chỉ sheet Nhóm, tùy chọn): khóa Phần chứa nhóm; nhóm con của Phần không có bài đọc, audio, lời thoại, video riêng",
            TITLE + ", " + INSTRUCTION + " (tùy chọn): tiêu đề và lời hướng dẫn (đề) của nhóm",
            PASSAGE + ", " + TRANSCRIPT + " (tùy chọn): HTML đơn giản, được làm sạch như CMS",
            AUDIO + ", " + VIDEO + " (tùy chọn): mã media M{số} chép từ Thư viện media (Video nhận cả mã của link YouTube) "
                    + "hoặc tên file, vd audio/part1.mp3, rồi chọn file hoặc thư mục khi nhập; "
                    + PLAY_LIMIT + ": số lần nghe tối đa",
            YOUTUBE + " (tùy chọn): mã hoặc link video YouTube; " + VIDEO_SEC + ": độ dài video",
            LAYOUT + " (tùy chọn, IELTS): đối tượng bố cục như CMS, vd {\"kind\":\"TABLE\",\"header\":[...],\"rows\":[[...]]}",
            G_ORDER + " (tùy chọn): số thứ tự của nhóm");

    // ---- ô ghép ----

    /** Ảnh của lựa chọn đặt ở cột "Ảnh A" cạnh "Lựa chọn A": mã|mô tả|cỡ|vị trí (D-196). */
    static final String IMAGE = "Ảnh";
    static final String CHOICE = "Lựa chọn";

    static boolean supportsRichText(String column) {
        return PROMPT.equals(column) || PASSAGE.equals(column) || TRANSCRIPT.equals(column) || column.startsWith(CHOICE + " ");
    }
}
