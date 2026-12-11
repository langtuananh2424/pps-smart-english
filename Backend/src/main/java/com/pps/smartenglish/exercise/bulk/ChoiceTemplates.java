package com.pps.smartenglish.exercise.bulk;

import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.pps.smartenglish.exercise.domain.QuestionType;
import com.pps.smartenglish.exercise.dto.CmsQuestionDtos.ChoiceInput;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.IntStream;
import org.springframework.stereotype.Component;

/** Các dạng có cả dán nhanh lẫn Excel (question-editor-spec 5.2, 5.3): trắc nghiệm, xếp khối. */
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

    /** Xếp khối (GRAMMAR_BUILD): các khối viết theo thứ tự đúng, ngăn bằng /. */
    @Component
    static class Build extends BaseTemplate {

        Build() {
            super(QuestionType.GRAMMAR_BUILD, List.of("Các khối"),
                    List.of("Các khối: các khối theo thứ tự ĐÚNG, ngăn bằng / (dấu / không dùng trong khối)", EXPLAIN_NOTE, TAGS_NOTE),
                    List.of(List.of("She / has / lived / here / since / 2010"), List.of("The new bridge / was built / by local workers")));
        }

        @Override
        Content content(RowCells row) {
            List<String> blocks = split(row.need("Các khối"), "/");
            if (blocks.size() < 2) {
                throw new RowException("Các khối", "Cần ít nhất 2 khối, ngăn bằng /");
            }
            ArrayNode order = arr();
            Map<String, String> byId = new LinkedHashMap<>();
            for (int i = 0; i < blocks.size(); i++) {
                byId.put("b" + (i + 1), blocks.get(i));
                order.add("b" + (i + 1));
            }
            ArrayNode shown = arr();
            // Trộn để học viên không thấy sẵn thứ tự đúng.
            shuffled(new ArrayList<>(byId.entrySet()), String.join("/", blocks))
                    .forEach(e -> shown.add(obj().put("id", e.getKey()).put("text", e.getValue())));
            ObjectNode payload = obj();
            payload.set("blocks", shown);
            return Content.of("Sắp xếp các khối thành câu hoàn chỉnh.", payload, obj().set("order", order));
        }
    }
}
