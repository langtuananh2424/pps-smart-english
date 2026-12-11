package com.pps.smartenglish.exercise.bulk;

import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.pps.smartenglish.exercise.domain.QuestionType;
import com.pps.smartenglish.exercise.dto.CmsQuestionDtos.ChoiceInput;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.IntStream;
import org.springframework.stereotype.Component;

/** Các dạng có cả dán nhanh lẫn Excel (question-editor-spec 5.2, 5.3): trắc nghiệm, sắp xếp. */
final class ChoiceTemplates {

    private ChoiceTemplates() {}

    private static final String EXPLAIN_NOTE = "Giải thích (tùy chọn): hiện sau khi học viên nộp bài";
    private static final String TAGS_NOTE = "Thẻ (tùy chọn): mã yếu tố ngữ pháp, ngăn bằng dấu phẩy (vd PASSIVE, INVERSION)";

    private static List<String> mcqColumns() {
        List<String> cols = new ArrayList<>(List.of(BaseTemplate.PROMPT));
        "ABCDEFGHIJ".chars().forEach(c -> cols.add("Lựa chọn " + (char) c));
        cols.add("Đáp án đúng");
        cols.add(BaseTemplate.TOPIC_TAGS);
        return cols;
    }

    private static List<String> numbered(String prefix, int n) {
        return IntStream.rangeClosed(1, n).mapToObj(i -> prefix + i).toList();
    }

    /** Trắc nghiệm một đáp án: đáp án đúng ghi nhãn A–J. */
    @Component
    static class Mcq extends BaseTemplate {

        Mcq() {
            super(QuestionType.CHOICE_ONE, mcqColumns(),
                    List.of("Đề: câu hỏi", "Lựa chọn A…J: nội dung từng lựa chọn, để trống ô không dùng (cần ít nhất 2)",
                            "Đáp án đúng: nhãn của đúng một lựa chọn (A–J)",
                            "Thẻ chủ đề (tùy chọn): Từ nối, Ngữ pháp; ngăn bằng dấu phẩy", EXPLAIN_NOTE, TAGS_NOTE),
                    List.of(sample("She was tired ___ she kept working.", "B", "Từ nối", "because", "although", "so"),
                            sample("Where will the meeting be held?", "B", "", "Room 1", "Room 2", "Room 3")));
        }

        private static List<String> sample(String prompt, String correct, String topicTag, String... options) {
            List<String> row = new ArrayList<>(List.of(prompt));
            for (int i = 0; i < 10; i++) {
                row.add(i < options.length ? options[i] : "");
            }
            row.add(correct);
            row.add(topicTag);
            return row;
        }

        @Override
        Content content(RowCells row) {
            String prompt = row.need(PROMPT);
            Map<String, String> options = row.suffixed("Lựa chọn");
            String correct = row.need("Đáp án đúng").toUpperCase(Locale.ROOT);
            if (options.keySet().stream().noneMatch(k -> k.toUpperCase(Locale.ROOT).equals(correct))) {
                throw new RowException("Đáp án đúng", "Không khớp lựa chọn nào đã điền");
            }
            List<ChoiceInput> choices = new ArrayList<>();
            options.forEach((k, v) -> choices.add(choice(k.toUpperCase(Locale.ROOT), v, k.toUpperCase(Locale.ROOT).equals(correct))));
            return new Content(prompt, null, null, choices);
        }
    }

    /**
     * Sắp xếp (ORDER, D-202): các khối viết theo thứ tự đúng, ngăn bằng /. Kiểu xếp "Chữ cái" (join NONE) tách ô thành từng ký tự.
     * Mẫu cũ "Xếp khối" chỉ có cột Các khối nên ra join SPACE như trước.
     */
    @Component
    static class Order extends BaseTemplate {

        private static final String KIND = "Kiểu xếp";

        Order() {
            super(QuestionType.ORDER, List.of("Các khối", KIND),
                    List.of("Các khối: các khối theo thứ tự ĐÚNG, ngăn bằng / (dấu / không dùng trong khối); kiểu Chữ cái thì ghi cả từ, vd cat",
                            KIND + " (tùy chọn): Từ (mặc định) hoặc Chữ cái", EXPLAIN_NOTE, TAGS_NOTE),
                    List.of(List.of("She / has / lived / here / since / 2010", "Từ"), List.of("The new bridge / was built / by local workers"),
                            List.of("planet", "Chữ cái")));
        }

        @Override
        Content content(RowCells row) {
            boolean letters = letters(row.get(KIND));
            List<String> blocks = letters ? row.need("Các khối").replaceAll("[/\\s]", "").codePoints().mapToObj(Character::toString).toList()
                    : split(row.need("Các khối"), "/");
            if (blocks.size() < 2) {
                throw new RowException("Các khối", letters ? "Cần ít nhất 2 chữ cái" : "Cần ít nhất 2 khối, ngăn bằng /");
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
            return Content.of(letters ? "Sắp xếp các chữ cái thành từ hoàn chỉnh." : "Sắp xếp các khối thành câu hoàn chỉnh.", payload, key);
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
