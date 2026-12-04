package com.pps.smartenglish.exercise.bulk;

import com.pps.smartenglish.exercise.domain.QuestionType;
import java.util.Map;
import java.util.Optional;

/**
 * Tên sheet/tiêu đề của file mẫu cũ (trước D-193), chưa ghi mã dạng. Chỉ tra khi không có mã, không khớp nhãn chuẩn
 * và không khớp tên enum; nhãn chuẩn mới không được thêm vào đây. "Trắc nghiệm" cũ nay là MCQ (cách dùng thực tế).
 */
final class LegacySheetNames {

    private static final Map<String, QuestionType> BY_NAME = Map.ofEntries(
            entry("Trắc nghiệm", QuestionType.MCQ),
            entry("Trắc nghiệm thường", QuestionType.MCQ),
            entry("Ghép hai vế", QuestionType.CONNECTIVE_MATCH),
            entry("Ghép", QuestionType.CONNECTIVE_MATCH), // tiêu đề rút gọn trong ví dụ của spec 5.2
            entry("Điền từ", QuestionType.CONNECTIVE_CLOZE),
            entry("Xếp khối", QuestionType.GRAMMAR_BUILD),
            entry("Viết lại (từ nối)", QuestionType.CONNECTIVE_REWRITE),
            entry("Viết lại (cấu trúc)", QuestionType.GRAMMAR_REWRITE),
            entry("Viết", QuestionType.WRITING),
            entry("Nói", QuestionType.SPEAKING),
            entry("Chọn nhiều đáp án", QuestionType.CHOICE_MULTI),
            entry("Đúng Sai", QuestionType.TRUE_FALSE),
            entry("Điền chữ", QuestionType.FILL_TEXT),
            entry("Hộp từ", QuestionType.WORD_BANK),
            entry("Chọn mục", QuestionType.MATCH_OPTIONS));

    private LegacySheetNames() {}

    private static Map.Entry<String, QuestionType> entry(String name, QuestionType type) {
        return Map.entry(RowCells.key(name), type);
    }

    static Optional<QuestionType> find(String name) {
        return Optional.ofNullable(BY_NAME.get(RowCells.key(name)));
    }
}
