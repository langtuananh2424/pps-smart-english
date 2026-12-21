package com.pps.smartenglish.exercise.bulk;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.pps.smartenglish.exercise.domain.QuestionType;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/**
 * Các dạng chỉ nhập bằng Excel (question-editor-spec 5.3): chọn trong câu, sửa lỗi, viết lại câu, viết, nói, đọc to từ.
 * Vị trí từ (Cụm, Vị trí từ sai) đếm từ 1 theo từ tách bởi khoảng trắng; dấu câu dính từ liền trước thì tính chung một từ.
 */
final class LanguageTemplates {

    private LanguageTemplates() {}

    private static final String SAMPLE_ANSWERS_NOTE = "Đáp án mẫu (tùy chọn): các câu trả lời chấp nhận, ngăn bằng |";
    private static final String SENTENCE = "Câu";
    private static final String DEFAULT_PROMPT_NOTE = "Đề để trống thì dùng lời hướng dẫn mặc định";

    private static List<String> tokens(String sentence) {
        return BaseTemplate.split(sentence, "\\s+");
    }

    private static ArrayNode strings(List<String> items) {
        ArrayNode a = BaseTemplate.arr();
        items.forEach(a::add);
        return a;
    }

    private static List<String> texts(JsonNode array) {
        List<String> out = new ArrayList<>();
        array.forEach(n -> out.add(n.asText()));
        return out;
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

    /** Chọn trong câu (PICK_IN_TEXT): cột Cụm dạng "3-6:PASSIVE; 8-9:INVERSION" (từ đầu-từ cuối:mã yếu tố). */
    @Component
    static class PickInText extends BaseTemplate {

        private static final String SELECT = "Cách chọn";
        private static final String SPANS = "Cụm";
        private static final String DEFAULT = "Chọn cụm từ thể hiện cấu trúc ngữ pháp trong câu.";
        private static final Pattern SPAN = Pattern.compile("(\\d+)(?:\\s*-\\s*(\\d+))?\\s*:\\s*([A-Za-z_]+)");

        PickInText() {
            super(QuestionType.PICK_IN_TEXT, List.of(SENTENCE, SPANS, SELECT, NewTypeTemplates.SCORING),
                    List.of("Câu: câu cần nhận diện, các từ cách nhau bằng khoảng trắng",
                            "Cụm: từ-đầu-từ-cuối:MÃ, ngăn bằng ; (vd 3-6:PASSIVE; 8-9:INVERSION), đếm từ 1",
                            SELECT + " (tùy chọn): Cụm từ (mặc định) hoặc Từ; kiểu Từ thì mỗi cụm chỉ một từ", NewTypeTemplates.SCORING_NOTE,
                            DEFAULT_PROMPT_NOTE),
                    List.of(sample(SENTENCE, "The book that I bought yesterday was expensive .", SPANS, "3-6:RELATIVE_CLAUSE"),
                            sample(SENTENCE, "The bridge was built in 1990 and has been repaired twice .", SPANS, "3-4:PASSIVE; 9-10:PASSIVE",
                                    NewTypeTemplates.SCORING, "Từng phần"),
                            sample(SENTENCE, "Seldom have I seen such a beautiful view .", SPANS, "1-3:INVERSION", SELECT, "Cụm từ")));
        }

        @Override
        Content content(RowCells row) {
            List<String> tokens = tokens(row.need(SENTENCE));
            ArrayNode spans = arr();
            for (String part : split(row.need(SPANS), ";")) {
                Matcher m = SPAN.matcher(part);
                if (!m.matches()) {
                    throw new RowException(SPANS, "Không đọc được \"" + part + "\", viết dạng 3-6:PASSIVE");
                }
                int start = Integer.parseInt(m.group(1));
                int end = m.group(2) == null ? start : Integer.parseInt(m.group(2));
                if (start < 1 || end < start || end > tokens.size()) {
                    throw new RowException(SPANS, "Vị trí phải trong 1.." + tokens.size() + " và từ đầu không sau từ cuối");
                }
                spans.add(obj().put("start", start - 1).put("end", end - 1).put("element", m.group(3).toUpperCase(Locale.ROOT)));
            }
            ObjectNode payload = obj();
            payload.set("tokens", strings(tokens));
            String select = row.get(SELECT) == null ? null : switch (RowCells.key(row.get(SELECT))) {
                case "từ" -> "WORD";
                case "cụm từ" -> "PHRASE";
                default -> throw new RowException(SELECT, "Chỉ nhận \"Từ\" hoặc \"Cụm từ\"");
            };
            if (select != null) {
                payload.put("select", select);
            }
            NewTypeTemplates.withScoring(payload, NewTypeTemplates.scoring(row));
            return Content.of(prompt(row, DEFAULT), payload, obj().set("spans", spans));
        }

        @Override
        Optional<Map<String, String>> cells(ExportQuestion q) {
            Map<String, String> m = base(q);
            m.put(SENTENCE, String.join(" ", texts(q.payload().path("tokens"))));
            List<String> spans = new ArrayList<>();
            for (JsonNode s : q.answerKey().path("spans")) {
                int start = s.path("start").asInt() + 1;
                int end = s.path("end").asInt() + 1;
                spans.add((start == end ? String.valueOf(start) : start + "-" + end) + ":" + s.path("element").asText());
            }
            m.put(SPANS, String.join("; ", spans));
            String select = q.payload().path("select").asText(null);
            if (select != null) {
                m.put(SELECT, "WORD".equals(select) ? "Từ" : "Cụm từ");
            }
            NewTypeTemplates.scoringCell(q.payload()).ifPresent(v -> m.put(NewTypeTemplates.SCORING, v));
            return Optional.of(m);
        }
    }

    /** Sửa lỗi (FIX_ERROR): một từ sai (vị trí từ 1) và các cách sửa chấp nhận. */
    @Component
    static class FixError extends BaseTemplate {

        private static final String POSITION = "Vị trí từ sai";
        private static final String FIXES = "Cách sửa";
        private static final String DEFAULT = "Tìm lỗi sai trong câu và sửa lại.";

        FixError() {
            super(QuestionType.FIX_ERROR, List.of(SENTENCE, POSITION, FIXES),
                    List.of("Câu: câu có một lỗi, các từ cách nhau bằng khoảng trắng", POSITION + ": thứ tự từ sai, đếm từ 1",
                            FIXES + ": các từ sửa đúng chấp nhận, ngăn bằng |", DEFAULT_PROMPT_NOTE),
                    List.of(sample(SENTENCE, "The letter was write by Tom .", POSITION, "4", FIXES, "written"),
                            sample(SENTENCE, "She have lived here since 2010 .", POSITION, "2", FIXES, "has"),
                            sample(SENTENCE, "He is more taller than his brother .", POSITION, "3", FIXES, "much | far",
                                    EXPLAIN, "Không dùng more với tính từ đã ở dạng so sánh hơn")));
        }

        @Override
        Content content(RowCells row) {
            List<String> tokens = tokens(row.need(SENTENCE));
            int position = positive(POSITION, row.need(POSITION));
            if (position > tokens.size()) {
                throw new RowException(POSITION, "Câu chỉ có " + tokens.size() + " từ");
            }
            ObjectNode payload = obj();
            payload.set("tokens", strings(tokens));
            ObjectNode key = obj().put("position", position - 1);
            key.set("corrections", strings(split(row.need(FIXES), "\\|")));
            return Content.of(prompt(row, DEFAULT), payload, key);
        }

        @Override
        Optional<Map<String, String>> cells(ExportQuestion q) {
            Map<String, String> m = base(q);
            m.put(SENTENCE, String.join(" ", texts(q.payload().path("tokens"))));
            m.put(POSITION, String.valueOf(q.answerKey().path("position").asInt() + 1));
            m.put(FIXES, String.join(" | ", texts(q.answerKey().path("corrections"))));
            return Optional.of(m);
        }
    }

    /**
     * Viết lại câu (REWRITE, D-202): cần Từ nối hoặc Yếu tố (mã yếu tố ngữ pháp). Không có đáp án mẫu thì Cam chấm.
     */
    @Component
    static class Rewrite extends BaseTemplate {

        private static final String ORIGINAL = "Câu gốc";
        private static final String WORD = "Từ nối";
        private static final String ELEMENT = "Yếu tố";
        private static final String ANSWERS = "Đáp án mẫu";

        Rewrite() {
            super(QuestionType.REWRITE, List.of(ORIGINAL, WORD, ELEMENT, ANSWERS),
                    List.of("Câu gốc: câu hoặc các câu cần viết lại", WORD + " (tùy chọn): từ nối bắt buộc có trong câu trả lời",
                            ELEMENT + " (tùy chọn): mã yếu tố ngữ pháp bắt buộc dùng (vd PASSIVE); cần điền Từ nối hoặc Yếu tố",
                            SAMPLE_ANSWERS_NOTE, DEFAULT_PROMPT_NOTE),
                    List.of(sample(ORIGINAL, "The test was difficult. Most students passed it.", WORD, "although", ANSWERS,
                                    "Although the test was difficult, most students passed it. | Most students passed the test although it was difficult."),
                            sample(ORIGINAL, "People say that regular exercise improves memory.", ELEMENT, "PASSIVE", ANSWERS,
                                    "Regular exercise is said to improve memory. | It is said that regular exercise improves memory."),
                            sample(ORIGINAL, "It rained heavily. The match went on.", WORD, "despite")));
        }

        @Override
        Content content(RowCells row) {
            String word = row.get(WORD);
            String element = row.get(ELEMENT);
            if (word == null && element == null) {
                throw new RowException(WORD, "Điền Từ nối hoặc Yếu tố");
            }
            ObjectNode payload = obj().put("sentence", row.need(ORIGINAL));
            if (word != null) {
                payload.put("requiredWord", word);
            }
            if (element != null) {
                payload.put("requiredElement", element.toUpperCase(Locale.ROOT));
            }
            String fallback = word != null ? "Viết lại câu, dùng từ nối \"" + word + "\"." : "Viết lại câu theo cấu trúc yêu cầu.";
            return Content.of(prompt(row, fallback), payload, accepted(row));
        }

        private static ObjectNode accepted(RowCells row) {
            String cell = row.get(ANSWERS);
            if (cell == null) {
                return null;
            }
            ObjectNode key = obj();
            key.set("accepted", strings(split(cell, "\\|")));
            return key;
        }

        @Override
        Optional<Map<String, String>> cells(ExportQuestion q) {
            Map<String, String> m = base(q);
            m.put(ORIGINAL, q.payload().path("sentence").asText());
            String word = q.payload().path("requiredWord").asText(null);
            String element = q.payload().path("requiredElement").asText(null);
            if (word != null) {
                m.put(WORD, word);
            }
            if (element != null) {
                m.put(ELEMENT, element);
            }
            if (q.answerKey() != null && q.answerKey().has("accepted")) {
                m.put(ANSWERS, String.join(" | ", texts(q.answerKey().path("accepted"))));
            }
            return Optional.of(m);
        }
    }

    /** Viết phát triển ý (WRITING): Đề là đề bài viết. */
    @Component
    static class Writing extends BaseTemplate {

        private static final String WORDS = "Số từ";

        Writing() {
            super(QuestionType.WRITING, List.of(WORDS),
                    List.of(WORDS + ": số từ yêu cầu tối thiểu; Đề là đề bài viết"),
                    List.of(sample(PROMPT, "Describe your favourite place in your city.", WORDS, "120"),
                            sample(PROMPT, "Write an email to a friend inviting them to your birthday party.", WORDS, "80")));
        }

        @Override
        Content content(RowCells row) {
            String task = row.need(PROMPT);
            return Content.of(task, obj().put("task", task).put("requiredWords", positive(WORDS, row.need(WORDS))), null);
        }

        @Override
        Optional<Map<String, String>> cells(ExportQuestion q) {
            Map<String, String> m = base(q);
            m.put(PROMPT, q.payload().path("task").asText());
            m.put(WORDS, String.valueOf(q.payload().path("requiredWords").asInt()));
            return Optional.of(m);
        }
    }

    /** Nói (SPEAKING): Part 1–3, thời gian tối đa tùy chọn (giây). Đề là câu hỏi cho học viên. */
    @Component
    static class Speaking extends BaseTemplate {

        private static final String PART = "Part";
        private static final String SECONDS = "Thời gian (giây)";

        Speaking() {
            super(QuestionType.SPEAKING, List.of(PART, SECONDS),
                    List.of("Part: 1, 2 hoặc 3; Đề là câu hỏi cho học viên",
                            SECONDS + ": tùy chọn, 10–180; trống thì theo mặc định của Part"),
                    List.of(sample(PROMPT, "What do you usually do on weekends?", PART, "1"),
                            sample(PROMPT, "Describe a book you enjoyed reading.", PART, "2", SECONDS, "120"),
                            sample(PROMPT, "Why do some people prefer living in big cities?", PART, "3")));
        }

        @Override
        Content content(RowCells row) {
            String prompt = row.need(PROMPT);
            ObjectNode payload = obj().put("part", positive(PART, row.need(PART))).put("prompt", prompt);
            String seconds = row.get(SECONDS);
            if (seconds != null) {
                payload.put("maxSeconds", positive(SECONDS, seconds));
            }
            return Content.of(prompt, payload, null);
        }

        @Override
        Optional<Map<String, String>> cells(ExportQuestion q) {
            Map<String, String> m = base(q);
            m.put(PROMPT, q.payload().path("prompt").asText());
            m.put(PART, String.valueOf(q.payload().path("part").asInt()));
            if (q.payload().has("maxSeconds")) {
                m.put(SECONDS, String.valueOf(q.payload().path("maxSeconds").asInt()));
            }
            return Optional.of(m);
        }
    }

    /**
     * Đọc to từ (PRONOUNCE_WORD, D-240): cột Từ bắt buộc; Chuỗi âm để trống thì máy chủ tra từ điển espeak (như giải nghĩa từ, D-242).
     * File xuất luôn ghi chuỗi âm đang lưu để nhập lại không đổi câu.
     */
    @Component
    static class PronounceWord extends BaseTemplate {

        private static final String WORD = "Từ";
        private static final String PHONES = "Chuỗi âm";
        private static final String DEFAULT = "Đọc to từ sau.";

        PronounceWord() {
            super(QuestionType.PRONOUNCE_WORD, List.of(WORD, PHONES),
                    List.of(WORD + ": từ hoặc cụm ngắn học viên đọc to, tối đa 100 ký tự",
                            PHONES + ": tùy chọn, âm IPA espeak giọng Mỹ cách nhau dấu cách (ví dụ k æ t); trống thì lấy từ từ điển",
                            DEFAULT_PROMPT_NOTE),
                    List.of(sample(WORD, "comfortable"),
                            sample(WORD, "vegetable"),
                            sample(WORD, "schedule", PHONES, "s k ɛ dʒ ʊ l")));
        }

        @Override
        Content content(RowCells row) {
            ObjectNode payload = obj().put("word", row.need(WORD));
            String phones = row.get(PHONES);
            if (phones != null) {
                payload.put("phones", phones);
            }
            return Content.of(prompt(row, DEFAULT), payload, null);
        }

        @Override
        Optional<Map<String, String>> cells(ExportQuestion q) {
            Map<String, String> m = base(q);
            m.put(WORD, q.payload().path("word").asText());
            m.put(PHONES, q.payload().path("phones").asText());
            return Optional.of(m);
        }
    }
}
