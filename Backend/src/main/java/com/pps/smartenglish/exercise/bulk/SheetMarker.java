package com.pps.smartenglish.exercise.bulk;

import com.pps.smartenglish.exercise.domain.QuestionType;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Dấu mã dạng trong sheet mẫu (D-193): một ô ở dòng tiêu đề, cột ẩn xa các cột dữ liệu, dạng "pps:type=CHOICE_ONE;v=3".
 * Nằm ngoài vùng cột dữ liệu nên người dùng thêm/xóa cột, đổi tên sheet hay đổi nhãn sau này không làm mất nhận dạng.
 */
final class SheetMarker {

    /** Tăng khi đổi cột của mẫu theo cách không tương thích. */
    static final int VERSION = 3;
    /** Cột CV (0-based 99): vượt MAX_COLUMNS của ExcelSource để không lẫn với cột dữ liệu. */
    static final int COLUMN = 99;

    private static final Pattern FORMAT = Pattern.compile("^pps:type=([A-Z_]+);v=([0-9]+)$");

    private SheetMarker() {}

    static String write(QuestionType type) {
        return "pps:type=" + type.name() + ";v=" + VERSION;
    }

    /** Mã dạng trong mẫu hiện hành hoặc cũ. */
    static Optional<String> read(String cell) {
        Matcher m = FORMAT.matcher(cell == null ? "" : cell.strip());
        if (!m.matches()) {
            return Optional.empty();
        }
        try {
            int version = Integer.parseInt(m.group(2));
            return version >= 1 && version <= VERSION ? Optional.of(m.group(1)) : Optional.empty();
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}
