package com.pps.smartenglish.exercise.bulk;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.pps.smartenglish.exercise.domain.QuestionType;
import com.pps.smartenglish.exercise.domain.TrueFalseVariant;
import com.pps.smartenglish.exercise.validation.LayoutIndex;
import com.pps.smartenglish.exercise.dto.BankPackage.ChoiceItem;
import com.pps.smartenglish.exercise.dto.CmsQuestionDtos.ChoiceInput;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.springframework.stereotype.Component;

/** Các kiểu chấm mới (FR-EX-04, FR-EX-05; cột chốt ở D-144), chỉ nhập bằng Excel. Cột "Cách chấm" theo D-140. */
final class NewTypeTemplates {

    private NewTypeTemplates() {}

    static final String SCORING = "Cách chấm";
    static final String SCORING_NOTE = "Cách chấm (tùy chọn): Từng phần hoặc Cả câu; để trống thì theo mặc định";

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

    /** Trống = mặc định của kiểu; không khớp thì báo đúng cột. */
    static String scoring(RowCells row) {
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

    static ObjectNode withScoring(ObjectNode payload, String scoring) {
        if (scoring != null) {
            payload.put("scoring", scoring);
        }
        return payload;
    }

    /** Ô Cách chấm cho file xuất; rỗng nếu payload không ghi cách chấm. */
    static Optional<String> scoringCell(JsonNode payload) {
        return switch (payload == null ? "" : payload.path("scoring").asText("")) {
            case "PARTIAL" -> Optional.of("Từng phần");
            case "ALL" -> Optional.of("Cả câu");
            default -> Optional.empty();
        };
    }

    /** Ô chung cho file xuất: Đề và Biến thể (nếu có). */
    private static Map<String, String> base(ExportQuestion q) {
        Map<String, String> m = new LinkedHashMap<>();
        m.put(BaseTemplate.PROMPT, BaseTemplate.promptCell(q));
        if (q.variant() != null) {
            m.put(BaseTemplate.VARIANT, q.variant());
        }
        return m;
    }

    /** Chọn nhiều đáp án: đáp án đúng ghi nhiều nhãn, vd "A, C". Ảnh lựa chọn như trắc nghiệm một đáp án. */
    @Component
    static class Multi extends BaseTemplate {

        private static final String PICK = "Số đáp án cần chọn";
        private static final String CORRECT = ChoiceTemplates.CORRECT;

        Multi() {
            super(QuestionType.CHOICE_MANY, cols(ChoiceTemplates.choiceColumns(), List.of(CORRECT, SCORING, PICK)),
                    List.of("Lựa chọn A…J: nội dung từng lựa chọn (cần ít nhất 2, có cả đúng lẫn sai)", ChoiceTemplates.IMAGE_NOTE,
                            CORRECT + ": các nhãn đúng, ngăn bằng dấu phẩy (vd A, C)", SCORING_NOTE,
                            PICK + " (tùy chọn): số nguyên từ 2 đến số lựa chọn, dùng làm hướng dẫn"),
                    List.of(sample(PROMPT, "Chọn các số chẵn.", "Lựa chọn A", "1", "Lựa chọn B", "2", "Lựa chọn C", "3", "Lựa chọn D", "4",
                                    CORRECT, "B, D"),
                            sample(PROMPT, "Chọn các màu.", "Lựa chọn A", "red", "Lựa chọn B", "dog", "Lựa chọn C", "blue",
                                    CORRECT, "A, C", SCORING, "Cả câu", PICK, "2"),
                            sample(PROMPT, "Which words are verbs?", "Lựa chọn A", "swim", "Lựa chọn B", "happy", "Lựa chọn C", "write",
                                    "Lựa chọn D", "table", CORRECT, "A, C", SCORING, "Từng phần")));
        }

        @Override
        Content content(RowCells row) {
            String prompt = row.need(PROMPT);
            Map<String, String> options = ChoiceTemplates.options(row);
            Set<String> correct = new LinkedHashSet<>();
            split(row.need(CORRECT), "[,;\\s]+").forEach(s -> correct.add(s.toUpperCase(Locale.ROOT)));
            if (!options.keySet().containsAll(correct)) {
                throw new RowException(CORRECT, "Có nhãn không khớp lựa chọn nào đã điền");
            }
            List<ChoiceInput> choices = new ArrayList<>();
            options.forEach((k, v) -> choices.add(choice(k, v, correct.contains(k))));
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

        @Override
        Optional<Map<String, String>> cells(ExportQuestion q) {
            JsonNode payload = q.payload();
            if (payload != null && payload.fieldNames().hasNext()) {
                List<String> keys = new ArrayList<>();
                payload.fieldNames().forEachRemaining(keys::add);
                if (!Set.of("scoring", "pick").containsAll(keys)) {
                    return Optional.empty();
                }
            }
            List<String> right = q.choiceList().stream().filter(c -> Boolean.TRUE.equals(c.isCorrect())).map(ChoiceItem::label).toList();
            return ChoiceTemplates.choiceCells(q).map(m -> {
                m.putAll(base(q));
                m.put(CORRECT, String.join(", ", right));
                scoringCell(payload).ifPresent(v -> m.put(SCORING, v));
                if (payload != null && payload.has("pick")) {
                    m.put(PICK, String.valueOf(payload.path("pick").asInt()));
                }
                return m;
            });
        }
    }

    /** Đúng/Sai (TRUE_FALSE): cột Biến thể (chung) là bộ lựa chọn TF, TFNG hoặc YNNG, bắt buộc. */
    @Component
    static class TrueFalse extends BaseTemplate {

        private static final String STATEMENT = "Nhận định";
        private static final String ANSWER = "Đáp án";
        private static final Map<String, String> SHORT = Map.of("T", "TRUE", "F", "FALSE", "NG", "NOT_GIVEN", "Y", "YES", "N", "NO");

        TrueFalse() {
            super(QuestionType.TRUE_FALSE, List.of(ANSWER, STATEMENT),
                    List.of("Biến thể (bắt buộc ở dạng này): TF (Đúng/Sai), TFNG (Đúng/Sai/Không nêu) hoặc YNNG (Có/Không/Không nêu)",
                            ANSWER + ": TRUE, FALSE, YES, NO, NOT_GIVEN (hoặc viết tắt T, F, Y, N, NG) thuộc biến thể đã chọn",
                            STATEMENT + " (tùy chọn): nếu trống, dùng đề câu"),
                    List.of(sample(PROMPT, "The sun rises in the west.", VARIANT, "TF", ANSWER, "FALSE"),
                            sample(PROMPT, "The writer likes tea.", VARIANT, "YNNG", ANSWER, "NG"),
                            sample(PROMPT, "Đọc đoạn văn và cho biết nhận định sau.", VARIANT, "TFNG", ANSWER, "T",
                                    STATEMENT, "The museum opened in 1990.")));
        }

        @Override
        Content content(RowCells row) {
            String code = row.get(VARIANT);
            TrueFalseVariant variant = TrueFalseVariant.fromCode(code == null ? null : code.toUpperCase(Locale.ROOT));
            if (variant == null) {
                throw new RowException(VARIANT, "Chỉ nhận TF, TFNG hoặc YNNG");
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

        @Override
        Optional<Map<String, String>> cells(ExportQuestion q) {
            Map<String, String> m = base(q);
            m.put(ANSWER, q.answerKey().path("value").asText());
            if (q.payload() != null && q.payload().has("statement")) {
                m.put(STATEMENT, q.payload().path("statement").asText());
            }
            return Optional.of(m);
        }
    }

    /**
     * Điền chỗ trống Cách A (GAP_FILL): chỗ trống viết {1}, {2} trong cột Đoạn (hoặc trong Đề nếu không có cột Đoạn, như dán nhanh);
     * không có {…} thì có một chỗ trống "1" ngay sau đề. Có cột Hộp từ thì mọi chỗ trống chọn từ hộp, không thì gõ chữ.
     */
    @Component
    static class GapFill extends BaseTemplate {

        private static final String PASSAGE = "Đoạn";
        private static final String BANK = "Hộp từ";
        private static final String ACCEPTED = "Đáp án chấp nhận";
        private static final String MAX_WORDS = "Số từ tối đa";
        private static final String GAP_ANSWER = "Đáp án chỗ ";

        GapFill() {
            super(QuestionType.GAP_FILL, cols(List.of(PASSAGE, BANK, ACCEPTED, MAX_WORDS), numbered(GAP_ANSWER, 6), List.of(SCORING)),
                    List.of(PASSAGE + " (tùy chọn): đoạn có chỗ trống ghi {1}, {2}…; có thì Đề là lời yêu cầu (trống thì dùng lời mặc định). "
                                    + "Không có Đoạn thì Đề là câu hỏi, chỗ trống {…} viết luôn trong Đề, hoặc một chỗ trống ngay sau đề",
                            BANK + " (tùy chọn): các từ cho học viên chọn, ngăn bằng |; có thì mọi chỗ trống chọn từ hộp",
                            ACCEPTED + ": đáp án của câu một chỗ trống, ngăn bằng |",
                            MAX_WORDS + " (tùy chọn): mỗi đáp án gõ không dài quá số từ này",
                            "Đáp án chỗ N: đáp án chấp nhận của chỗ {N}, ngăn bằng | (chọn từ hộp thì ghi đúng một từ trong hộp)",
                            SCORING_NOTE, "Biến thể (tùy chọn): DICTATION (chép chính tả), SENTENCE hoặc SHORT"),
                    List.of(sample(PROMPT, "The capital of France is ___.", ACCEPTED, "Paris", MAX_WORDS, "1"),
                            sample(PASSAGE, "He stayed home {1} it rained. {2} he was ill, he went out.",
                                    GAP_ANSWER + "1", "because | since", GAP_ANSWER + "2", "Although | Though"),
                            sample(PROMPT, "Chọn từ trong hộp để điền vào mỗi chỗ trống.", PASSAGE, "The {1} sat on the {2}.",
                                    BANK, "cat | mat | sky", GAP_ANSWER + "1", "cat", GAP_ANSWER + "2", "mat")));
        }

        @Override
        Content content(RowCells row) {
            String passage = row.get(PASSAGE);
            String text = passage != null ? passage : row.need(PROMPT);
            String column = passage != null ? PASSAGE : PROMPT;
            Matcher bad = Pattern.compile("\\{([^{}]*)\\}").matcher(text);
            while (bad.find()) {
                if (!LayoutIndex.PLACEHOLDER.matcher(bad.group()).matches()) {
                    throw new RowException(column, "Chỗ trống " + bad.group() + " sai: chỉ dùng chữ, số, - hoặc _ (tối đa 40 ký tự), ví dụ {1}");
                }
            }
            Set<String> ids = new LinkedHashSet<>();
            Matcher m = LayoutIndex.PLACEHOLDER.matcher(text);
            while (m.find()) {
                ids.add(m.group(1));
            }
            boolean inline = !ids.isEmpty();
            if (!inline && passage != null) {
                throw new RowException(PASSAGE, "Đoạn cần ít nhất một chỗ trống {1}");
            }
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
            String fallback = bankCell != null ? "Chọn từ trong hộp để điền vào mỗi chỗ trống." : "Điền từ thích hợp vào mỗi chỗ trống.";
            String prompt = !inline ? text : passage != null ? prompt(row, fallback) : fallback;
            return new Content(prompt, withScoring(payload, scoring(row)), obj().set("gaps", answers), null);
        }

        /** Chỉ dạng mọi chỗ trống cùng kiểu (gõ hoặc chọn hộp) và cùng số từ tối đa; còn lại để cột JSON. */
        @Override
        Optional<Map<String, String>> cells(ExportQuestion q) {
            JsonNode p = q.payload();
            JsonNode gaps = p.path("gaps");
            boolean bank = p.has("bank");
            Set<String> modes = new LinkedHashSet<>();
            Set<String> maxes = new LinkedHashSet<>();
            gaps.forEach(g -> {
                modes.add(g.path("mode").asText());
                maxes.add(g.path("maxWords").asText(""));
            });
            if (modes.size() != 1 || !modes.contains(bank ? "BANK" : "TYPE") || maxes.size() != 1) {
                return Optional.empty();
            }
            Map<String, String> m = base(q);
            Map<String, String> words = new LinkedHashMap<>();
            if (bank) {
                p.path("bank").path("words").forEach(w -> words.put(w.path("id").asText(), w.path("text").asText()));
                m.put(BANK, String.join(" | ", words.values()));
            }
            String max = maxes.iterator().next();
            if (!max.isEmpty()) {
                m.put(MAX_WORDS, max);
            }
            boolean inline = p.has("text");
            if (inline) {
                m.put(PASSAGE, p.path("text").asText());
            } else if (gaps.size() != 1 || !"1".equals(gaps.get(0).path("id").asText())) {
                return Optional.empty();
            }
            for (JsonNode g : gaps) {
                String id = g.path("id").asText();
                JsonNode answer = q.answerKey().path("gaps").path(id);
                String cell;
                if (bank) {
                    cell = words.get(answer.path("option").asText());
                } else {
                    List<String> accepted = new ArrayList<>();
                    answer.path("accepted").forEach(a -> accepted.add(a.asText()));
                    cell = String.join(" | ", accepted);
                }
                m.put(inline ? GAP_ANSWER + id : ACCEPTED, cell);
            }
            scoringCell(p).ifPresent(v -> m.put(SCORING, v));
            return Optional.of(m);
        }
    }

    /**
     * Nối cặp Cách A (MATCH): mỗi mục chọn một lựa chọn chung A–H; cột Đáp án dạng "1-A, 2-C".
     * Cột Cặp (Vế trái/Vế phải, chấm cả câu) là đường của dán nhanh.
     */
    @Component
    static class Match extends BaseTemplate {

        private static final Pattern PAIR = Pattern.compile("(\\d+)\\s*-\\s*([A-Za-z0-9]+)");
        private static final Pattern PAIR_NUM = Pattern.compile("(\\d+)\\s*-\\s*(\\d+)");
        private static final Pattern ITEM_ID = Pattern.compile("i(\\d+)");
        private static final Pattern OPTION_ID = Pattern.compile("[A-Z]");
        private static final String PAIRS = "Cặp";
        private static final String ANSWER = "Đáp án";

        Match() {
            super(QuestionType.MATCH,
                    cols(numbered("Mục ", 6), lettered("Lựa chọn ", 8), List.of(ANSWER, SCORING)),
                    List.of("Mục N: các mục cần chọn lựa chọn cho, đánh số từ 1", "Lựa chọn A…H: danh sách lựa chọn chung",
                            ANSWER + ": mục-lựa chọn, ngăn bằng dấu phẩy (vd 1-A, 2-C); mỗi mục đúng một đáp án", SCORING_NOTE),
                    List.of(sample(PROMPT, "Chọn tiêu đề cho từng đoạn.", "Mục 1", "Paragraph one", "Mục 2", "Paragraph two",
                                    "Lựa chọn A", "Cats at home", "Lựa chọn B", "Dogs at work", "Lựa chọn C", "Birds in trees", ANSWER, "1-A, 2-B"),
                            sample(PROMPT, "Match each word with its meaning.", "Mục 1", "huge", "Mục 2", "tiny", "Mục 3", "rapid",
                                    "Lựa chọn A", "very small", "Lựa chọn B", "very big", "Lựa chọn C", "fast", ANSWER, "1-B, 2-A, 3-C",
                                    SCORING, "Từng phần")));
        }

        @Override
        Content content(RowCells row) {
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
            payload.put("display", "LINES"); // đường nối cho kiểu ghép của dán nhanh
            return Content.of(prompt, withScoring(payload, scoring), obj().set("matches", matches));
        }

        /** Chỉ Cách A với mục i1, i2… và lựa chọn A, B…; kiểu ghép hai vế hay id khác để cột JSON. */
        @Override
        Optional<Map<String, String>> cells(ExportQuestion q) {
            Map<String, String> m = base(q);
            for (JsonNode item : q.payload().path("items")) {
                Matcher id = ITEM_ID.matcher(item.path("id").asText());
                if (!id.matches()) {
                    return Optional.empty();
                }
                m.put("Mục " + id.group(1), item.path("text").asText());
            }
            for (JsonNode option : q.payload().path("options")) {
                String id = option.path("id").asText();
                if (!OPTION_ID.matcher(id).matches()) {
                    return Optional.empty();
                }
                m.put("Lựa chọn " + id, option.path("text").asText());
            }
            List<String> pairs = new ArrayList<>();
            q.answerKey().path("matches").fields().forEachRemaining(e -> pairs.add(e.getKey().substring(1) + "-" + e.getValue().asText()));
            m.put(ANSWER, String.join(", ", pairs));
            scoringCell(q.payload()).ifPresent(v -> m.put(SCORING, v));
            return Optional.of(m);
        }
    }
}
