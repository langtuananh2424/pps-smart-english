package com.pps.smartenglish.exercise.bulk;

import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.pps.smartenglish.exercise.domain.QuestionType;
import com.pps.smartenglish.exercise.domain.TopicTag;
import com.pps.smartenglish.exercise.domain.TrueFalseVariant;
import com.pps.smartenglish.exercise.validation.LayoutIndex;
import com.pps.smartenglish.exercise.dto.CmsQuestionDtos.ChoiceInput;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.springframework.stereotype.Component;

/** Các kiểu chấm mới (FR-EX-04, FR-EX-05; cột chốt ở D-144), chỉ nhập bằng Excel. Cột "Cách chấm" theo D-140. */
final class NewTypeTemplates {

    private NewTypeTemplates() {}

    private static final String EXPLAIN_NOTE = "Giải thích (tùy chọn): hiện sau khi học viên nộp bài";
    private static final String TAGS_NOTE = "Thẻ (tùy chọn): mã yếu tố ngữ pháp, ngăn bằng dấu phẩy";
    private static final String SCORING = "Cách chấm";
    private static final String SCORING_NOTE = "Cách chấm (tùy chọn): Từng phần hoặc Cả câu; để trống thì theo mặc định";

    private static List<String> numbered(String prefix, int n) {
        return IntStream.rangeClosed(1, n).mapToObj(i -> prefix + i).toList();
    }

    private static List<String> lettered(String prefix, int n) {
        return IntStream.range(0, n).mapToObj(i -> prefix + (char) ('A' + i)).toList();
    }

    @SafeVarargs
    private static List<String> cols(List<String>... parts) {
        return Stream.of(parts).flatMap(List::stream).toList();
    }

    /** Dòng mẫu: các nhóm ô, mỗi nhóm được đệm trống tới đúng số cột của nhóm (tránh đếm tay). */
    @SafeVarargs
    private static List<String> row(int[] widths, List<String>... groups) {
        List<String> out = new ArrayList<>();
        for (int i = 0; i < widths.length; i++) {
            List<String> g = i < groups.length ? groups[i] : List.of();
            for (int j = 0; j < widths[i]; j++) {
                out.add(j < g.size() ? g.get(j) : "");
            }
        }
        return out;
    }

    /** Trống = mặc định của kiểu; không khớp thì báo đúng cột. */
    private static String scoring(RowCells row) {
        String v = row.get(SCORING);
        if (v == null) {
            return null;
        }
        return switch (RowCells.key(v)) {
            case "từng phần" -> "PARTIAL";
            case "cả câu" -> "ALL";
            default -> throw new RowException(SCORING, "Chỉ nhận \"Từng phần\" hoặc \"Cả câu\"");
        };
    }

    private static ObjectNode withScoring(ObjectNode payload, String scoring) {
        if (scoring != null) {
            payload.put("scoring", scoring);
        }
        return payload;
    }

    /** Chọn nhiều đáp án: đáp án đúng ghi nhiều nhãn, vd "A, C". */
    @Component
    static class Multi extends BaseTemplate {

        private static final String PICK = "Số đáp án cần chọn";

        Multi() {
            super(QuestionType.CHOICE_MANY, cols(List.of(PROMPT), lettered("Lựa chọn ", 10), List.of("Đáp án đúng", SCORING, PICK)),
                    List.of("Đề: câu hỏi", "Lựa chọn A…J: nội dung từng lựa chọn (cần ít nhất 2, có cả đúng lẫn sai)",
                            "Đáp án đúng: các nhãn đúng, ngăn bằng dấu phẩy (vd A, C)", SCORING_NOTE,
                            "Số đáp án cần chọn (tùy chọn): số nguyên từ 2 đến số lựa chọn, dùng làm hướng dẫn", EXPLAIN_NOTE, TAGS_NOTE),
                    List.of(row(new int[] {1, 10, 3}, List.of("Chọn các số chẵn."), List.of("1", "2", "3", "4"), List.of("B, D")),
                            row(new int[] {1, 10, 3}, List.of("Chọn các màu."), List.of("red", "dog", "blue"), List.of("A, C", "Cả câu", "2"))));
        }

        @Override
        Content content(RowCells row) {
            String prompt = row.need(PROMPT);
            Map<String, String> options = row.suffixed("Lựa chọn");
            Set<String> correct = new LinkedHashSet<>();
            split(row.need("Đáp án đúng"), "[,;\\s]+").forEach(s -> correct.add(s.toUpperCase(Locale.ROOT)));
            Set<String> labels = new LinkedHashSet<>();
            options.keySet().forEach(k -> labels.add(k.toUpperCase(Locale.ROOT)));
            if (!labels.containsAll(correct)) {
                throw new RowException("Đáp án đúng", "Có nhãn không khớp lựa chọn nào đã điền");
            }
            List<ChoiceInput> choices = new ArrayList<>();
            options.forEach((k, v) -> choices.add(choice(k.toUpperCase(Locale.ROOT), v, correct.contains(k.toUpperCase(Locale.ROOT)))));
            ObjectNode payload = withScoring(obj(), scoring(row));
            String pick = row.get(PICK);
            if (pick != null) {
                int count = positive(PICK, pick);
                if (count < 2 || count > choices.size()) {
                    throw new RowException(PICK, "Phải từ 2 đến số lựa chọn");
                }
                payload.put("pick", count);
            }
            return new Content(prompt, payload.isEmpty() ? null : payload, null, choices);
        }
    }

    /** Đúng/Sai (TRUE_FALSE): bộ lựa chọn TF, TFNG hoặc YNNG. */
    @Component
    static class TrueFalse extends BaseTemplate {

        private static final String VARIANT = "Biến thể";
        private static final String LEGACY_VARIANT = "Bộ lựa chọn";
        private static final String STATEMENT = "Nhận định";
        private static final String ANSWER = "Đáp án";
        private static final Map<String, String> SHORT = Map.of("T", "TRUE", "F", "FALSE", "NG", "NOT_GIVEN", "Y", "YES", "N", "NO");

        TrueFalse() {
            super(QuestionType.TRUE_FALSE, List.of(PROMPT, VARIANT, ANSWER, STATEMENT),
                    List.of("Đề: câu hỏi", "Biến thể: TF (Đúng/Sai), TFNG (Đúng/Sai/Không nêu) hoặc YNNG (Có/Không/Không nêu)",
                            "Đáp án: TRUE, FALSE, YES, NO, NOT_GIVEN (hoặc viết tắt T, F, Y, N, NG) thuộc biến thể đã chọn",
                            "Nhận định (tùy chọn): nếu trống, dùng đề câu", EXPLAIN_NOTE, TAGS_NOTE),
                    List.of(List.of("The sun rises in the west.", "TF", "FALSE"), List.of("The writer likes tea.", "YNNG", "NG")));
        }

        @Override
        Content content(RowCells row) {
            String field = row.get(VARIANT) == null && row.get(LEGACY_VARIANT) != null ? LEGACY_VARIANT : VARIANT;
            String code = row.get(field);
            String legacy = row.legacyVariant();
            TrueFalseVariant variant = TrueFalseVariant.fromCode(code == null ? legacy : code.toUpperCase(Locale.ROOT));
            if (variant == null) {
                throw new RowException(field, "Chỉ nhận TF, TFNG hoặc YNNG");
            }
            if (legacy != null && !legacy.equals(variant.name())) {
                throw new RowException(field, "Biến thể không khớp với mẫu cũ");
            }
            String answer = row.need(ANSWER).toUpperCase(Locale.ROOT).replace(' ', '_');
            String value = SHORT.getOrDefault(answer, answer);
            if (!variant.options().contains(value)) {
                throw new RowException(ANSWER, "Đáp án phải thuộc biến thể đã chọn");
            }
            String statement = row.get(STATEMENT);
            ObjectNode payload = statement == null ? null : obj().put("statement", statement);
            return new Content(row.need(PROMPT), payload, obj().put("value", value), null, variant.name());
        }
    }

    /**
     * Điền chỗ trống Cách A (GAP_FILL): chỗ trống viết {1}, {2} trong đề; đề không có {…} thì có một chỗ trống "1" ngay sau đề.
     * Có cột Hộp từ thì mọi chỗ trống chọn từ hộp, không thì gõ chữ. Mẫu cũ (FILL_TEXT, WORD_BANK, CONNECTIVE_CLOZE) đọc được qua đây.
     */
    @Component
    static class GapFill extends BaseTemplate {

        private static final String BANK = "Hộp từ";
        private static final String ACCEPTED = "Đáp án chấp nhận";
        private static final String MAX_WORDS = "Số từ tối đa";
        private static final String VARIANT = "Biến thể";
        private static final String GAP_ANSWER = "Đáp án chỗ ";

        GapFill() {
            super(QuestionType.GAP_FILL, cols(List.of(PROMPT, VARIANT, BANK, ACCEPTED, MAX_WORDS), numbered(GAP_ANSWER, 6), List.of(SCORING)),
                    List.of("Đề: câu hỏi, hoặc đoạn có chỗ trống ghi {1}, {2}…; không có {…} thì một chỗ trống nằm ngay sau đề",
                            "Biến thể (tùy chọn): DICTATION (chép chính tả), SENTENCE hoặc SHORT",
                            "Hộp từ (tùy chọn): các từ cho học viên chọn, ngăn bằng |; có thì mọi chỗ trống chọn từ hộp",
                            "Đáp án chấp nhận: đáp án của câu một chỗ trống, ngăn bằng |",
                            "Số từ tối đa (tùy chọn): mỗi đáp án gõ không dài quá số từ này",
                            "Đáp án chỗ N: đáp án chấp nhận của chỗ {N}, ngăn bằng | (chọn từ hộp thì ghi đúng một từ trong hộp)",
                            SCORING_NOTE, EXPLAIN_NOTE, TAGS_NOTE),
                    List.of(row(new int[] {1, 1, 1, 1, 1, 6, 1}, List.of("The capital of France is ___."), List.of(), List.of(), List.of("Paris"), List.of("1")),
                            row(new int[] {1, 1, 1, 1, 1, 6, 1}, List.of("He stayed home {1} it rained. {2} he was ill, he went out."), List.of(), List.of(), List.of(), List.of(),
                                    List.of("because | since", "Although | Though")),
                            row(new int[] {1, 1, 1, 1, 1, 6, 1}, List.of("The {1} sat on the {2}."), List.of(), List.of("cat | mat | sky"), List.of(), List.of(),
                                    List.of("cat", "mat"))));
        }

        @Override
        Content content(RowCells row) {
            String text = row.need(PROMPT);
            if (row.legacy()) { // mẫu cũ nhận "{ 1 }" có khoảng trắng
                text = text.replaceAll("\\{\\s*([^{}]*?)\\s*\\}", "{$1}");
            }
            Matcher bad = Pattern.compile("\\{([^{}]*)\\}").matcher(text);
            while (bad.find()) {
                if (!LayoutIndex.PLACEHOLDER.matcher(bad.group()).matches()) {
                    throw new RowException(PROMPT, "Chỗ trống " + bad.group() + " sai: chỉ dùng chữ, số, - hoặc _ (tối đa 40 ký tự), ví dụ {1}");
                }
            }
            Set<String> ids = new LinkedHashSet<>();
            Matcher m = LayoutIndex.PLACEHOLDER.matcher(text);
            while (m.find()) {
                ids.add(m.group(1));
            }
            boolean inline = !ids.isEmpty();
            if (!inline) {
                ids.add("1");
            }
            for (String k : row.suffixed(GAP_ANSWER.strip()).keySet()) {
                if (ids.stream().noneMatch(id -> id.toLowerCase(Locale.ROOT).equals(k))) {
                    throw new RowException(GAP_ANSWER + k, "Đề không có chỗ trống {" + k + "}");
                }
            }
            String bankCell = row.get(BANK);
            Map<String, String> bank = new LinkedHashMap<>(); // chữ viết thường -> id từ
            ObjectNode payload = obj();
            if (inline) {
                payload.put("text", text);
            }
            if (bankCell != null) {
                ArrayNode words = payload.putObject("bank").putArray("words");
                for (String w : split(bankCell, "\\|")) {
                    if (bank.putIfAbsent(w.toLowerCase(Locale.ROOT), "w" + (bank.size() + 1)) == null) {
                        words.add(obj().put("id", bank.get(w.toLowerCase(Locale.ROOT))).put("text", w));
                    }
                }
            }
            String max = row.get(MAX_WORDS);
            ArrayNode gaps = payload.putArray("gaps");
            ObjectNode answers = obj();
            for (String id : ids) {
                String cell = row.get(GAP_ANSWER + id);
                if (cell == null && !inline) {
                    cell = row.get(ACCEPTED);
                }
                if (cell == null) {
                    throw new RowException(inline ? GAP_ANSWER + id : ACCEPTED, "Không được để trống");
                }
                ObjectNode gap = gaps.addObject().put("id", id).put("mode", bankCell == null ? "TYPE" : "BANK");
                if (bankCell != null) {
                    String word = bank.get(cell.strip().toLowerCase(Locale.ROOT));
                    if (word == null) {
                        throw new RowException(inline ? GAP_ANSWER + id : ACCEPTED, "Phải là một từ trong hộp từ");
                    }
                    answers.putObject(id).put("option", word);
                } else {
                    if (max != null) {
                        gap.put("maxWords", positive(MAX_WORDS, max));
                    }
                    ArrayNode accepted = answers.putObject(id).putArray("accepted");
                    split(cell, "\\|").forEach(accepted::add);
                }
            }
            String variant = row.get(VARIANT) == null ? row.legacyVariant() : row.get(VARIANT).toUpperCase(Locale.ROOT);
            String prompt = !inline ? text : bankCell != null ? "Chọn từ trong hộp để điền vào mỗi chỗ trống." : "Điền từ thích hợp vào mỗi chỗ trống.";
            // Sheet CONNECTIVE_CLOZE cũ chấm cả câu; không ghi cột Chấm điểm thì giữ luật đó.
            String scoring = scoring(row) != null ? scoring(row) : row.legacyTopicTag() == TopicTag.CONNECTIVE ? "ALL" : null;
            return new Content(prompt, withScoring(payload, scoring), obj().set("gaps", answers), null, variant);
        }
    }

    /**
     * Nối cặp Cách A (MATCH): mỗi mục chọn một lựa chọn chung A–H; cột Đáp án dạng "1-A, 2-C".
     * Mẫu cũ đọc được qua đây: "Ghép hai vế" (cột Vế trái/Vế phải/Cặp, chấm cả câu) và mã IELTS_MATCH_* (Cách B, nhóm có bố cục
     * mới lưu được nên dòng nhập bị CMS từ chối nếu không thuộc nhóm).
     */
    @Component
    static class Match extends BaseTemplate {

        private static final Pattern PAIR = Pattern.compile("(\\d+)\\s*-\\s*([A-Za-z0-9]+)");
        private static final Pattern PAIR_NUM = Pattern.compile("(\\d+)\\s*-\\s*(\\d+)");
        private static final String PAIRS = "Cặp";
        private static final String ANSWER = "Đáp án";

        Match() {
            super(QuestionType.MATCH,
                    cols(List.of(PROMPT), numbered("Mục ", 6), lettered("Lựa chọn ", 8), List.of(ANSWER, SCORING)),
                    List.of("Đề: yêu cầu của câu", "Mục N: các mục cần chọn lựa chọn cho, đánh số từ 1",
                            "Lựa chọn A…H: danh sách lựa chọn chung", "Đáp án: mục-lựa chọn, ngăn bằng dấu phẩy (vd 1-A, 2-C); mỗi mục đúng một đáp án",
                            SCORING_NOTE, EXPLAIN_NOTE, TAGS_NOTE),
                    List.of(row(new int[] {1, 6, 8, 2}, List.of("Chọn tiêu đề cho từng đoạn."), List.of("Paragraph one", "Paragraph two"),
                            List.of("Cats at home", "Dogs at work", "Birds in trees"), List.of("1-A, 2-B"))));
        }

        @Override
        Content content(RowCells row) {
            if (row.legacyVariant() != null) {
                return single(row);
            }
            if (row.get(PAIRS) != null) {
                return connective(row);
            }
            Map<String, String> items = row.suffixed("Mục");
            Map<String, String> options = row.suffixed("Lựa chọn");
            ObjectNode matches = obj();
            Matcher m = PAIR.matcher(row.need(ANSWER));
            while (m.find()) {
                String option = m.group(2).toLowerCase(Locale.ROOT);
                if (!items.containsKey(m.group(1))) {
                    throw new RowException(ANSWER, "Mục " + m.group(1) + " chưa điền");
                }
                if (!options.containsKey(option)) {
                    throw new RowException(ANSWER, "Lựa chọn " + m.group(2).toUpperCase(Locale.ROOT) + " chưa điền");
                }
                matches.put("i" + m.group(1), m.group(2).toUpperCase(Locale.ROOT));
            }
            ObjectNode payload = obj();
            ArrayNode i = payload.putArray("items");
            items.forEach((k, v) -> i.add(obj().put("id", "i" + k).put("text", v)));
            ArrayNode o = payload.putArray("options");
            options.forEach((k, v) -> o.add(obj().put("id", k.toUpperCase(Locale.ROOT)).put("text", v)));
            return Content.of(row.need(PROMPT), withScoring(payload, scoring(row)), obj().set("matches", matches));
        }

        /** Mã IELTS_MATCH_* cũ: mỗi dòng một câu Cách B, Đề là mục, Đáp án là id lựa chọn trong bố cục nhóm. */
        private static Content single(RowCells row) {
            String text = row.need(PROMPT);
            return new Content(text, obj().put("item", text), obj().put("option", row.need(ANSWER)), null, row.legacyVariant());
        }

        /** Mẫu "Ghép hai vế": cột Cặp dạng "1-3, 2-1" ghép vế trái 1 với vế phải 3; chấm cả câu như trước. */
        private static Content connective(RowCells row) {
            String prompt = row.need(PROMPT);
            Map<String, String> left = row.suffixed("Vế trái");
            Map<String, String> right = row.suffixed("Vế phải");
            ObjectNode matches = obj();
            Matcher m = PAIR_NUM.matcher(row.need(PAIRS));
            while (m.find()) {
                if (!left.containsKey(m.group(1))) {
                    throw new RowException(PAIRS, "Vế trái " + m.group(1) + " chưa điền");
                }
                if (!right.containsKey(m.group(2))) {
                    throw new RowException(PAIRS, "Vế phải " + m.group(2) + " chưa điền");
                }
                matches.put("l" + m.group(1), "r" + m.group(2));
            }
            if (matches.isEmpty()) {
                throw new RowException(PAIRS, "Không đọc được cặp nào, viết dạng 1-3, 2-1");
            }
            ObjectNode payload = obj();
            ArrayNode l = payload.putArray("items");
            left.forEach((k, v) -> l.add(obj().put("id", "l" + k).put("text", v)));
            ArrayNode r = payload.putArray("options");
            // Thứ tự vế phải bị trộn để payload (học viên thấy) không lộ đáp án; ghép đúng nhờ id.
            shuffled(new ArrayList<>(right.entrySet()), prompt).forEach(e -> r.add(obj().put("id", "r" + e.getKey()).put("text", e.getValue())));
            String scoring = scoring(row) != null ? scoring(row) : "ALL";
            payload.put("display", "LINES"); // "Ghép hai vế" cũ vẽ đường nối
            return Content.of(prompt, withScoring(payload, scoring), obj().set("matches", matches));
        }
    }
}
