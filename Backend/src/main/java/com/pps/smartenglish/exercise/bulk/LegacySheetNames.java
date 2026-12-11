package com.pps.smartenglish.exercise.bulk;

import com.pps.smartenglish.exercise.domain.QuestionType;
import com.pps.smartenglish.exercise.domain.TopicTag;
import java.util.Map;
import java.util.Optional;

/**
 * Tên và mã dạng cũ. Các bí danh đã gộp có thể mang biến thể hoặc thẻ chủ đề theo mẫu gốc.
 */
final class LegacySheetNames {

    record Alias(QuestionType type, String variant, TopicTag topicTag) {}

    private static final Alias CONNECTIVE_CHOICE = new Alias(QuestionType.CHOICE_ONE, null, TopicTag.CONNECTIVE);
    private static final Alias CONNECTIVE_CLOZE = new Alias(QuestionType.GAP_FILL, null, TopicTag.CONNECTIVE);
    private static final Alias CONNECTIVE_MATCH = new Alias(QuestionType.MATCH, null, TopicTag.CONNECTIVE);
    private static final Alias REWRITE_CONNECTIVE = new Alias(QuestionType.REWRITE, null, TopicTag.CONNECTIVE);
    private static final Alias REWRITE_GRAMMAR = new Alias(QuestionType.REWRITE, null, TopicTag.GRAMMAR);
    private static final Alias ORDER_GRAMMAR = new Alias(QuestionType.ORDER, null, TopicTag.GRAMMAR);
    private static final Alias PICK_GRAMMAR = new Alias(QuestionType.PICK_IN_TEXT, null, TopicTag.GRAMMAR);
    private static final Alias FIX_GRAMMAR = new Alias(QuestionType.FIX_ERROR, null, TopicTag.GRAMMAR);
    private static final Alias TFNG = new Alias(QuestionType.TRUE_FALSE, "TFNG", null);
    private static final Alias YNNG = new Alias(QuestionType.TRUE_FALSE, "YNNG", null);

    private static final Map<String, Alias> BY_NAME = Map.ofEntries(
            entry("Trắc nghiệm", QuestionType.CHOICE_ONE),
            entry("Trắc nghiệm thường", QuestionType.CHOICE_ONE),
            entry("MCQ", QuestionType.CHOICE_ONE),
            entry("CONNECTIVE_MCQ", CONNECTIVE_CHOICE),
            entry("Trắc nghiệm từ nối", CONNECTIVE_CHOICE),
            entry("Ghép hai vế", CONNECTIVE_MATCH),
            entry("Ghép", CONNECTIVE_MATCH), // tiêu đề rút gọn trong ví dụ của spec 5.2
            entry("CONNECTIVE_MATCH", CONNECTIVE_MATCH),
            entry("Ghép hai vế bằng từ nối", CONNECTIVE_MATCH),
            entry("Điền từ", CONNECTIVE_CLOZE),
            entry("CONNECTIVE_CLOZE", CONNECTIVE_CLOZE),
            entry("Điền từ nối vào đoạn văn", CONNECTIVE_CLOZE),
            entry("Xếp khối", ORDER_GRAMMAR),
            entry("Xếp khối thành câu", ORDER_GRAMMAR),
            entry("GRAMMAR_BUILD", ORDER_GRAMMAR),
            entry("LETTER_ORDER", QuestionType.ORDER),
            entry("Nhận diện cấu trúc", PICK_GRAMMAR),
            entry("GRAMMAR_IDENTIFY", PICK_GRAMMAR),
            entry("Tìm và sửa lỗi", FIX_GRAMMAR),
            entry("GRAMMAR_SPOT_FIX", FIX_GRAMMAR),
            entry("Viết lại (từ nối)", REWRITE_CONNECTIVE),
            entry("Viết lại câu với từ nối", REWRITE_CONNECTIVE),
            entry("CONNECTIVE_REWRITE", REWRITE_CONNECTIVE),
            entry("Viết lại (cấu trúc)", REWRITE_GRAMMAR),
            entry("Viết lại câu theo cấu trúc", REWRITE_GRAMMAR),
            entry("GRAMMAR_REWRITE", REWRITE_GRAMMAR),
            entry("Viết", QuestionType.WRITING),
            entry("Nói", QuestionType.SPEAKING),
            entry("Chọn nhiều đáp án", QuestionType.CHOICE_MANY),
            entry("CHOICE_MULTI", QuestionType.CHOICE_MANY),
            entry("Đúng Sai", QuestionType.TRUE_FALSE),
            entry("IELTS_TFNG", TFNG),
            entry("True / False / Not Given", TFNG),
            entry("True - False - Not Given", TFNG),
            entry("True False Not Given", TFNG),
            entry("IELTS_YNNG", YNNG),
            entry("Yes / No / Not Given", YNNG),
            entry("Yes - No - Not Given", YNNG),
            entry("Yes No Not Given", YNNG),
            entry("Điền chữ", QuestionType.GAP_FILL),
            entry("FILL_TEXT", QuestionType.GAP_FILL),
            entry("Gõ đáp án vào chỗ trống", QuestionType.GAP_FILL),
            entry("Hộp từ", QuestionType.GAP_FILL),
            entry("WORD_BANK", QuestionType.GAP_FILL),
            entry("Chọn từ trong hộp từ", QuestionType.GAP_FILL),
            entry("Chọn mục", QuestionType.MATCH),
            entry("MATCH_OPTIONS", QuestionType.MATCH),
            entry("Chọn đáp án từ danh sách chung", QuestionType.MATCH),
            entry("IELTS_MATCH_INFO", ielts("MATCH_INFO")),
            entry("IELTS_MATCH_HEADINGS", ielts("MATCH_HEADINGS")),
            entry("IELTS_MATCH_FEATURES", ielts("MATCH_FEATURES")),
            entry("IELTS_MATCH_ENDINGS", ielts("MATCH_ENDINGS")),
            entry("IELTS_MATCHING", ielts("MATCHING")),
            entry("IELTS_MAP", ielts("MAP")));

    private LegacySheetNames() {}

    private static Alias ielts(String variant) {
        return new Alias(QuestionType.MATCH, variant, null);
    }

    private static Map.Entry<String, Alias> entry(String name, QuestionType type) {
        return entry(name, new Alias(type, null, null));
    }

    private static Map.Entry<String, Alias> entry(String name, Alias alias) {
        return Map.entry(RowCells.key(name), alias);
    }

    static Optional<Alias> find(String name) {
        return Optional.ofNullable(BY_NAME.get(RowCells.key(name)));
    }
}
