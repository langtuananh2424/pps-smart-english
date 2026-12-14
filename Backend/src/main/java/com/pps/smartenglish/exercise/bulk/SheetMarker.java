package com.pps.smartenglish.exercise.bulk;

import com.pps.smartenglish.exercise.domain.QuestionType;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Dấu nhận dạng sheet của mẫu (D-193): một ô ở dòng tiêu đề, cột ẩn xa các cột dữ liệu. Sheet câu hỏi ghi
 * "pps:type=CHOICE_ONE;v=4", sheet Phần/Nhóm/Hướng dẫn ghi "pps:sheet=PARTS;v=4". Nằm ngoài vùng cột dữ liệu nên người dùng
 * thêm/xóa cột, đổi tên sheet hay đổi nhãn sau này không làm mất nhận dạng.
 */
final class SheetMarker {

    /** Tăng khi đổi mẫu theo cách không tương thích. v4 (PR 7c): thêm Phần, Nhóm, khóa câu, media, ảnh lựa chọn. */
    static final int VERSION = 4;
    /** Cột CV (0-based 99): vượt MAX_COLUMNS của ExcelSource để không lẫn với cột dữ liệu. */
    static final int COLUMN = 99;

    private static final Pattern FORMAT = Pattern.compile("^pps:(type|sheet)=([A-Z_]+);v=([0-9]+)$");

    /** Loại sheet: câu hỏi của một dạng, Phần, Nhóm, hoặc Hướng dẫn (bỏ qua khi đọc). */
    enum Section { QUESTION, PARTS, GROUPS, GUIDE }

    /** code là mã dạng câu (tên enum) với QUESTION, null với các sheet khác. */
    record Marker(Section section, String code) {}

    private SheetMarker() {}

    static String write(QuestionType type) {
        return "pps:type=" + type.name() + ";v=" + VERSION;
    }

    static String write(Section section) {
        return "pps:sheet=" + section.name() + ";v=" + VERSION;
    }

    /** Dấu của mẫu hiện hành; phiên bản khác hoặc loại sheet lạ coi như không hợp lệ. */
    static Optional<Marker> read(String cell) {
        Matcher m = FORMAT.matcher(cell == null ? "" : cell.strip());
        if (!m.matches()) {
            return Optional.empty();
        }
        try {
            if (Integer.parseInt(m.group(3)) != VERSION) {
                return Optional.empty();
            }
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
        if ("type".equals(m.group(1))) {
            return Optional.of(new Marker(Section.QUESTION, m.group(2)));
        }
        return switch (m.group(2)) {
            case "PARTS" -> Optional.of(new Marker(Section.PARTS, null));
            case "GROUPS" -> Optional.of(new Marker(Section.GROUPS, null));
            case "GUIDE" -> Optional.of(new Marker(Section.GUIDE, null));
            default -> Optional.empty();
        };
    }
}
