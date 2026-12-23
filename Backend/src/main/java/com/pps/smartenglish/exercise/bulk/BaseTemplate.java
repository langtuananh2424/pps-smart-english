package com.pps.smartenglish.exercise.bulk;

import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.pps.smartenglish.exercise.domain.QuestionType;
import com.pps.smartenglish.exercise.domain.TopicTag;
import com.pps.smartenglish.exercise.dto.CmsQuestionDtos.ChoiceInput;
import com.pps.smartenglish.exercise.dto.CmsQuestionDtos.CreateQuestion;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.regex.Pattern;

/**
 * Khung chung (Template Method): cột chung đầu và cuối sheet (ExcelColumns) có ở mọi dạng; lớp con chỉ dựng nội dung riêng của dạng
 * và (tùy chọn) đổi ngược câu đang lưu thành ô cho file xuất. Ô có thẻ HTML đi đường promptHtml/contentHtml để bị làm sạch như khi soạn
 * tay; ô chữ thường giữ nguyên.
 */
abstract class BaseTemplate implements ImportTemplate {

    static final String EXPLAIN = ExcelColumns.EXPLAIN;
    static final String TAGS = ExcelColumns.TAGS;
    static final String TOPIC_TAGS = ExcelColumns.TOPIC_TAGS;
    static final String SKILL = ExcelColumns.SKILL;
    static final String PROMPT = ExcelColumns.PROMPT;
    static final String VARIANT = ExcelColumns.VARIANT;

    static final Pattern HTML_TAG = Pattern.compile("<[A-Za-z/!?]");
    private static final Map<String, String> SKILLS = Map.of("nghe", "LISTENING", "đọc", "READING", "ngữ pháp", "GRAMMAR");
    private static final JsonNodeFactory JSON = JsonNodeFactory.instance;

    /** Nội dung riêng của dạng; prompt là câu hiển thị (có thể là lời hướng dẫn mặc định). */
    record Content(String prompt, ObjectNode payload, ObjectNode answerKey, List<ChoiceInput> choices, String variant) {
        Content(String prompt, ObjectNode payload, ObjectNode answerKey, List<ChoiceInput> choices) {
            this(prompt, payload, answerKey, choices, null);
        }

        static Content of(String prompt, ObjectNode payload, ObjectNode key) {
            return new Content(prompt, payload, key, null);
        }
    }

    private final QuestionType type;
    private final List<String> columns;
    private final List<String> notes;
    private final List<Map<String, String>> samples;

    BaseTemplate(QuestionType type, List<String> columns, List<String> notes, List<Map<String, String>> samples) {
        this.type = type;
        this.columns = columns;
        this.notes = notes;
        this.samples = samples;
    }

    abstract Content content(RowCells row);

    /** Ô riêng của dạng (kể cả Đề, Biến thể) cho câu đang lưu; rỗng nếu cột riêng không diễn tả được câu này. */
    Optional<Map<String, String>> cells(ExportQuestion q) {
        return Optional.empty();
    }

    @Override
    public final Optional<Map<String, String>> exportCells(ExportQuestion q) {
        try {
            return cells(q);
        } catch (RuntimeException e) { // payload lệch cấu trúc mong đợi: để file xuất dùng cột JSON
            return Optional.empty();
        }
    }

    @Override
    public final QuestionType type() {
        return type;
    }

    @Override
    public final List<String> columns() {
        List<String> all = new ArrayList<>(ExcelColumns.HEAD);
        all.addAll(columns);
        all.addAll(ExcelColumns.TAIL);
        return all;
    }

    @Override
    public final List<String> columnNotes() {
        List<String> all = new ArrayList<>(ExcelColumns.HEAD_NOTES);
        all.addAll(notes);
        all.addAll(ExcelColumns.TAIL_NOTES);
        return all;
    }

    /** Dòng mẫu theo đúng thứ tự cột; cột không có trong mẫu để trống. */
    @Override
    public final List<List<String>> samples() {
        List<String> cols = columns();
        return samples.stream().map(m -> cols.stream().map(c -> m.getOrDefault(c, "")).toList()).toList();
    }

    @Override
    public final CreateQuestion toRequest(RowCells row) {
        Content c = content(row);
        boolean html = HTML_TAG.matcher(c.prompt()).find();
        String variant = c.variant() != null ? c.variant() : variantCell(row);
        return new CreateQuestion(type.name(), html ? null : c.prompt(), html ? c.prompt() : null, null, c.payload(), c.answerKey(),
                c.choices(), row.get(EXPLAIN), null, tags(row.get(TAGS)), skill(row.get(SKILL)), null, null, variant, topicTags(row));
    }

    static String variantCell(RowCells row) {
        String v = row.get(VARIANT);
        return v == null ? null : v.toUpperCase(Locale.ROOT);
    }

    /** Dạng tự sinh lời đề: ô Đề (nếu có) thay lời mặc định. */
    static String prompt(RowCells row, String fallback) {
        String p = row.get(PROMPT);
        return p != null ? p : fallback;
    }

    /** Ô Đề cho file xuất: đề HTML nếu có, không thì đề chữ. */
    static String promptCell(ExportQuestion q) {
        return q.promptHtml() != null ? q.promptHtml() : q.prompt();
    }

    /** Dòng mẫu dạng cặp cột, giá trị. */
    static Map<String, String> sample(String... columnValues) {
        Map<String, String> m = new LinkedHashMap<>();
        for (int i = 0; i + 1 < columnValues.length; i += 2) {
            m.put(columnValues[i], columnValues[i + 1]);
        }
        return m;
    }

    // ---- tiện ích cho lớp con ----

    static ObjectNode obj() {
        return JSON.objectNode();
    }

    static ArrayNode arr() {
        return JSON.arrayNode();
    }

    static ChoiceInput choice(String label, String text, boolean correct) {
        boolean html = HTML_TAG.matcher(text).find();
        return new ChoiceInput(label, html ? null : text, html ? text : null, correct, null);
    }

    /** Tách theo dấu phân cách, bỏ phần rỗng. */
    static List<String> split(String s, String regex) {
        return Arrays.stream(s.split(regex)).map(String::strip).filter(x -> !x.isEmpty()).toList();
    }

    /** Nhận mã (LISTENING...) hoặc nhãn tiếng Việt; giá trị lạ để DTO báo lỗi. */
    static String skill(String cell) {
        if (cell == null) {
            return null;
        }
        return SKILLS.getOrDefault(cell.strip().toLowerCase(Locale.ROOT), cell.strip().toUpperCase(Locale.ROOT));
    }

    static List<String> tags(String cell) {
        return cell == null ? List.of() : split(cell, "[,;]").stream().map(t -> t.toUpperCase(Locale.ROOT)).toList();
    }

    static List<String> topicTags(RowCells row) {
        String cell = row.get(TOPIC_TAGS);
        List<String> tags = new ArrayList<>();
        if (cell != null) {
            for (String value : split(cell, "[,;]")) {
                TopicTag tag = Arrays.stream(TopicTag.values())
                        .filter(t -> t.name().equalsIgnoreCase(value) || t.label().equalsIgnoreCase(value))
                        .findFirst().orElseThrow(() -> new RowException(TOPIC_TAGS, "import_topic_tag_only", "Từ nối", "Ngữ pháp"));
                if (!tags.contains(tag.name())) {
                    tags.add(tag.name());
                }
            }
        }
        return tags;
    }

    /** Số nguyên dương trong ô; lỗi thì báo đúng cột. */
    static int positive(String column, String value) {
        try {
            int n = Integer.parseInt(value.strip());
            if (n >= 1) {
                return n;
            }
        } catch (NumberFormatException ignored) {
            // báo lỗi bên dưới
        }
        throw new RowException(column, "import_integer_min", 1);
    }

    /**
     * Trộn có hạt giống cố định (cùng nội dung ra cùng thứ tự) để payload không lộ đáp án qua thứ tự nhập; luôn khác
     * thứ tự gốc khi có từ 2 phần tử.
     */
    static <T> List<T> shuffled(List<T> items, String seed) {
        List<T> out = new ArrayList<>(items);
        Collections.shuffle(out, new Random(seed.hashCode()));
        if (out.size() > 1 && out.equals(items)) {
            Collections.rotate(out, 1);
        }
        return out;
    }
}
