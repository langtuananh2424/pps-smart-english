package com.pps.smartenglish.exercise.bulk;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.pps.smartenglish.exercise.domain.QuestionType;
import com.pps.smartenglish.exercise.dto.BankPackage.ChoiceItem;
import com.pps.smartenglish.exercise.dto.CmsQuestionDtos.ChoiceInput;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import org.springframework.stereotype.Component;

/** Các dạng có cả dán nhanh lẫn Excel (question-editor-spec 5.2, 5.3): trắc nghiệm, sắp xếp. */
final class ChoiceTemplates {

    private ChoiceTemplates() {}

    static final String CORRECT = "Đáp án đúng";
    static final String IMAGE_NOTE = "Ảnh A…J (tùy chọn): ảnh của lựa chọn, dạng mã|mô tả|cỡ|vị trí, vd M57|Xe buýt|MD|center "
            + "(cỡ SM, MD, LG; vị trí center, top, bottom, left, right); lựa chọn chỉ có ảnh thì để trống ô Lựa chọn";

    /** "Lựa chọn A", "Ảnh A", … "Lựa chọn J", "Ảnh J": ảnh đặt ngay cạnh lựa chọn của nó. */
    static List<String> choiceColumns() {
        List<String> cols = new ArrayList<>();
        "ABCDEFGHIJ".chars().forEach(c -> {
            cols.add(ExcelColumns.CHOICE + " " + (char) c);
            cols.add(ExcelColumns.IMAGE + " " + (char) c);
        });
        return cols;
    }

    /** Lựa chọn theo nhãn (A, B…): có chữ hoặc chỉ có ảnh (chữ rỗng); thứ tự theo nhãn. */
    static Map<String, String> options(RowCells row) {
        Map<String, String> out = new TreeMap<>();
        row.suffixed(ExcelColumns.IMAGE).keySet().forEach(k -> out.put(k.toUpperCase(Locale.ROOT), ""));
        row.suffixed(ExcelColumns.CHOICE).forEach((k, v) -> out.put(k.toUpperCase(Locale.ROOT), v));
        return out;
    }

    /** Ô lựa chọn và ảnh của câu đang lưu; rỗng nếu có lựa chọn HTML khác ảnh + chữ, có giải thích riêng hoặc nhãn ngoài A–J. */
    static Optional<Map<String, String>> choiceCells(ExportQuestion q) {
        Map<String, String> out = new LinkedHashMap<>();
        for (ChoiceItem c : q.choiceList()) {
            if (c.label() == null || !c.label().matches("[A-J]") || c.contentHtml() != null || c.explanation() != null || c.content() == null) {
                return Optional.empty();
            }
            out.put(ExcelColumns.CHOICE + " " + c.label(), c.content());
            if (c.image() != null) {
                out.put(ExcelColumns.IMAGE + " " + c.label(), ExcelRows.imageCell(c.image()));
            }
        }
        return Optional.of(out);
    }

    /** Trắc nghiệm một đáp án: đáp án đúng ghi nhãn A–J. */
    @Component
    static class Mcq extends BaseTemplate {

        Mcq() {
            super(QuestionType.CHOICE_ONE, cols(),
                    List.of("Lựa chọn A…J: nội dung từng lựa chọn, để trống ô không dùng (cần ít nhất 2)", IMAGE_NOTE,
                            CORRECT + ": nhãn của đúng một lựa chọn (A–J)"),
                    List.of(sample(ExcelColumns.GROUP, "G1", PROMPT, "She was tired ___ she kept working.", "Lựa chọn A", "because", "Lựa chọn B", "although",
                                    "Lựa chọn C", "so", CORRECT, "B", TOPIC_TAGS, "Từ nối", EXPLAIN, "although: mặc dù"),
                            sample(ExcelColumns.GROUP, "G1", PROMPT, "Where will the meeting be held?", "Lựa chọn A", "Room 1", "Lựa chọn B", "Room 2",
                                    "Lựa chọn C", "Room 3", CORRECT, "B"),
                            sample(PROMPT, "Which word is a verb?", "Lựa chọn A", "run", "Lựa chọn B", "blue", CORRECT, "A", TAGS, "")));
        }

        private static List<String> cols() {
            List<String> cols = new ArrayList<>(choiceColumns());
            cols.add(CORRECT);
            return cols;
        }

        @Override
        Content content(RowCells row) {
            String prompt = row.need(PROMPT);
            Map<String, String> options = options(row);
            String correct = row.need(CORRECT).toUpperCase(Locale.ROOT);
            if (!options.containsKey(correct)) {
                throw new RowException(CORRECT, "Không khớp lựa chọn nào đã điền");
            }
            List<ChoiceInput> choices = new ArrayList<>();
            options.forEach((k, v) -> choices.add(choice(k, v, k.equals(correct))));
            return new Content(prompt, null, null, choices);
        }

        @Override
        Optional<Map<String, String>> cells(ExportQuestion q) {
            if (q.payload() != null && !q.payload().isEmpty()) {
                return Optional.empty();
            }
            List<ChoiceItem> right = q.choiceList().stream().filter(c -> Boolean.TRUE.equals(c.isCorrect())).toList();
            if (right.size() != 1) {
                return Optional.empty();
            }
            return choiceCells(q).map(m -> {
                m.put(PROMPT, promptCell(q));
                m.put(CORRECT, right.get(0).label());
                if (q.variant() != null) {
                    m.put(VARIANT, q.variant());
                }
                return m;
            });
        }
    }

    /**
     * Sắp xếp (ORDER, D-202): các khối viết theo thứ tự đúng, ngăn bằng /. Kiểu xếp "Chữ cái" (join NONE) tách ô thành từng ký tự.
     * Không có cột Kiểu xếp (dán nhanh) thì join SPACE. Đề để trống thì dùng lời hướng dẫn mặc định.
     */
    @Component
    static class Order extends BaseTemplate {

        private static final String KIND = "Kiểu xếp";
        private static final String BLOCKS = "Các khối";
        private static final String WORDS_PROMPT = "Sắp xếp các khối thành câu hoàn chỉnh.";
        private static final String LETTERS_PROMPT = "Sắp xếp các chữ cái thành từ hoàn chỉnh.";

        Order() {
            super(QuestionType.ORDER, List.of(BLOCKS, KIND),
                    List.of(BLOCKS + ": các khối theo thứ tự ĐÚNG, ngăn bằng / (dấu / không dùng trong khối); kiểu Chữ cái thì ghi cả từ, vd cat",
                            KIND + " (tùy chọn): Từ (mặc định) hoặc Chữ cái", "Đề để trống thì dùng lời hướng dẫn mặc định"),
                    List.of(sample(BLOCKS, "She / has / lived / here / since / 2010", KIND, "Từ"),
                            sample(BLOCKS, "The new bridge / was built / by local workers"),
                            sample(BLOCKS, "planet", KIND, "Chữ cái")));
        }

        @Override
        Content content(RowCells row) {
            boolean letters = letters(row.get(KIND));
            List<String> blocks = letters ? row.need(BLOCKS).replaceAll("[/\\s]", "").codePoints().mapToObj(Character::toString).toList()
                    : split(row.need(BLOCKS), "/");
            if (blocks.size() < 2) {
                throw new RowException(BLOCKS, letters ? "Cần ít nhất 2 chữ cái" : "Cần ít nhất 2 khối, ngăn bằng /");
            }
            List<Map.Entry<String, String>> units = new ArrayList<>();
            for (int i = 0; i < blocks.size(); i++) {
                units.add(Map.entry("u" + (i + 1), blocks.get(i)));
            }
            ArrayNode shown = arr();
            // Trộn để học viên không thấy sẵn thứ tự đúng.
            shuffled(units, String.join("/", blocks)).forEach(e -> shown.add(obj().put("id", e.getKey()).put("text", e.getValue())));
            ObjectNode payload = obj();
            payload.set("units", shown);
            payload.put("join", letters ? "NONE" : "SPACE");
            ObjectNode key = obj();
            key.putArray("accepted").add(String.join(letters ? "" : " ", blocks));
            return Content.of(prompt(row, letters ? LETTERS_PROMPT : WORDS_PROMPT), payload, key);
        }

        /**
         * Lúc lưu, id khối được đổi ngẫu nhiên (học viên không đoán được thứ tự), nên thứ tự đúng dựng lại từ đáp án chấp nhận duy nhất.
         * Không dựng được (nhiều đáp án, khối không ghép thành đáp án) thì để cột JSON.
         */
        @Override
        Optional<Map<String, String>> cells(ExportQuestion q) {
            JsonNode accepted = q.answerKey() == null ? null : q.answerKey().path("accepted");
            if (accepted == null || accepted.size() != 1) {
                return Optional.empty();
            }
            boolean letters = "NONE".equals(q.payload().path("join").asText());
            List<String> texts = new ArrayList<>();
            q.payload().path("units").forEach(u -> texts.add(u.path("text").asText()));
            List<String> ordered = ordered(texts, accepted.get(0).asText(), letters ? "" : " ");
            if (ordered == null) {
                return Optional.empty();
            }
            Map<String, String> m = new LinkedHashMap<>();
            m.put(PROMPT, promptCell(q));
            m.put(BLOCKS, String.join(letters ? "" : " / ", ordered));
            m.put(KIND, letters ? "Chữ cái" : "Từ");
            if (q.variant() != null) {
                m.put(VARIANT, q.variant());
            }
            return Optional.of(m);
        }

        /** Xếp các khối sao cho nối bằng sep ra đúng answer (thử lui khi có khối trùng chữ); null nếu không xếp được. */
        static List<String> ordered(List<String> texts, String answer, String sep) {
            List<String> out = new ArrayList<>();
            return place(new ArrayList<>(texts), answer, 0, sep, out) ? out : null;
        }

        private static boolean place(List<String> left, String answer, int pos, String sep, List<String> out) {
            if (left.isEmpty()) {
                return pos == answer.length();
            }
            Set<String> tried = new HashSet<>();
            for (int i = 0; i < left.size(); i++) {
                String t = left.get(i);
                if (!tried.add(t) || !answer.startsWith(t, pos)) {
                    continue;
                }
                int next = pos + t.length();
                if (left.size() > 1) {
                    if (!answer.startsWith(sep, next)) {
                        continue;
                    }
                    next += sep.length();
                }
                left.remove(i);
                out.add(t);
                if (place(left, answer, next, sep, out)) {
                    return true;
                }
                out.removeLast();
                left.add(i, t);
            }
            return false;
        }

        private static boolean letters(String cell) {
            if (cell == null) {
                return false;
            }
            return switch (RowCells.key(cell)) {
                case "từ" -> false;
                case "chữ cái" -> true;
                default -> throw new RowException(KIND, "Chỉ nhận \"Từ\" hoặc \"Chữ cái\"");
            };
        }
    }
}
