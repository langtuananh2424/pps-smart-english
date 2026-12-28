package com.pps.smartenglish.exercise.bulk;

import com.pps.smartenglish.shared.error.Msg;
import com.fasterxml.jackson.core.JsonFactory;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.exc.UnrecognizedPropertyException;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.pps.smartenglish.exercise.bulk.ImportSource.SourceRow;
import com.pps.smartenglish.exercise.dto.BankPackage;
import com.pps.smartenglish.exercise.dto.BankPackage.ChoiceItem;
import com.pps.smartenglish.exercise.dto.BankPackage.GroupItem;
import com.pps.smartenglish.exercise.dto.BankPackage.Image;
import com.pps.smartenglish.exercise.dto.BankPackage.MediaItem;
import com.pps.smartenglish.exercise.dto.BankPackage.Origin;
import com.pps.smartenglish.exercise.dto.BankPackage.QuestionItem;
import com.pps.smartenglish.exercise.dto.CmsQuestionDtos.CreateQuestion;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Dòng từ file/Dán nhanh thành gói pps-bank/1, và chiều ngược lại cho các ô ghép (ảnh lựa chọn, media) khi xuất.
 * Lỗi của chính dòng (ô sai cú pháp) gắn vào Origin để bộ kiểm báo đúng sheet, dòng, cột thay vì dừng cả file.
 */
final class ExcelRows {

    private ExcelRows() {}

    /** Ô "Dữ liệu (JSON)": phần nội dung mà cột riêng của dạng không diễn tả được. */
    record DataCell(JsonNode payload, JsonNode answerKey, List<ChoiceItem> choices, String instruction, String transcriptExcerpt) {}

    // Ô Excel tối đa 32767 ký tự nên chỉ cần chặn độ sâu lồng; trường lạ bị từ chối như file JSON.
    private static final JsonMapper DATA_MAPPER = JsonMapper.builder(JsonFactory.builder()
                    .streamReadConstraints(PackageJson.constraints(PackageJson.MAX_DEPTH).build()).build())
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES).enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).build();

    private static final List<String> ROLES = List.of("INLINE", "DIAGRAM");

    static BankPackage build(List<SourceRow> rows) {
        List<GroupItem> parts = new ArrayList<>();
        List<GroupItem> groups = new ArrayList<>();
        List<QuestionItem> questions = new ArrayList<>();
        for (SourceRow sr : rows) {
            switch (sr.section()) {
                case PARTS -> parts.add(group(sr, true));
                case GROUPS -> groups.add(group(sr, false));
                default -> questions.add(question(sr));
            }
        }
        return new BankPackage(BankPackage.FORMAT, parts, groups, questions);
    }

    // ---- câu ----

    static QuestionItem question(SourceRow sr) {
        if (sr.error() != null) {
            return blank(new Origin(sr.sheet(), sr.line(), "row", sr.error()));
        }
        String key = null;
        try {
            var cells = cells(sr);
            key = cells.get(ExcelColumns.KEY);
            String group = cells.get(ExcelColumns.GROUP);
            Integer order = number(cells, ExcelColumns.ORDER, 0);
            List<MediaItem> media = media(cells.get(ExcelColumns.MEDIA));
            String data = cells.get(ExcelColumns.DATA);
            Origin origin = new Origin(sr.sheet(), sr.line(), null, null);
            QuestionItem item = data != null ? fromData(sr.template(), cells, data, origin) : withImages(item(sr.template().toRequest(cells), origin), cells);
            return new QuestionItem(key, group, item.type(), item.variant(), order, item.prompt(), item.promptHtml(), item.choices(), item.payload(),
                    item.answerKey(), item.explanation(), item.tags(), item.topicTags(), item.skill(), item.instruction(), item.transcriptExcerpt(),
                    media, origin);
        } catch (RowException e) { // giữ khóa để người soạn thấy câu nào lỗi
            QuestionItem b = blank(new Origin(sr.sheet(), sr.line(), e.field(), e.msg()));
            return key == null ? b : new QuestionItem(key, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null,
                    null, b.origin());
        }
    }

    /** Câu nhập bằng cột JSON: đề, biến thể, giải thích, thẻ, kỹ năng vẫn lấy từ cột chung. */
    private static QuestionItem fromData(ImportTemplate template, RowCells cells, String json, Origin origin) {
        DataCell d;
        try {
            d = DATA_MAPPER.readValue(json, DataCell.class);
        } catch (UnrecognizedPropertyException e) {
            throw new RowException(ExcelColumns.DATA, "import_data_unknown_field", e.getPropertyName());
        } catch (JsonProcessingException e) {
            throw new RowException(ExcelColumns.DATA, "import_data_invalid");
        }
        if (d == null) {
            throw new RowException(ExcelColumns.DATA, "import_data_object");
        }
        String prompt = cells.need(ExcelColumns.PROMPT);
        boolean html = BaseTemplate.HTML_TAG.matcher(prompt).find();
        return new QuestionItem(null, null, template.type().name(), BaseTemplate.variantCell(cells), null, html ? null : prompt,
                html ? prompt : null, d.choices(), d.payload(), d.answerKey(), cells.get(ExcelColumns.EXPLAIN),
                BaseTemplate.tags(cells.get(ExcelColumns.TAGS)), BaseTemplate.topicTags(cells), BaseTemplate.skill(cells.get(ExcelColumns.SKILL)),
                d.instruction(), d.transcriptExcerpt(), null, origin);
    }

    /** Gắn ảnh từ cột "Ảnh A"… vào lựa chọn cùng nhãn. */
    private static QuestionItem withImages(QuestionItem item, RowCells cells) {
        Map<String, String> images = cells.suffixed(ExcelColumns.IMAGE);
        if (images.isEmpty() || item.choices() == null) {
            return item;
        }
        List<ChoiceItem> choices = item.choices().stream().map(c -> {
            String cell = images.get(c.label().toLowerCase(Locale.ROOT));
            if (cell == null) {
                return c;
            }
            Image img = image(ExcelColumns.IMAGE + " " + c.label(), cell);
            String content = c.content() == null || c.content().isEmpty() ? null : c.content();
            return new ChoiceItem(c.label(), content, c.contentHtml(), img, c.isCorrect(), c.explanation());
        }).toList();
        return new QuestionItem(item.key(), item.group(), item.type(), item.variant(), item.sortOrder(), item.prompt(), item.promptHtml(), choices,
                item.payload(), item.answerKey(), item.explanation(), item.tags(), item.topicTags(), item.skill(), item.instruction(),
                item.transcriptExcerpt(), item.media(), item.origin());
    }

    /** Request CMS thành mục gói (1-1). groupId gửi thẳng ở bước xác nhận là dòng lỗi: nhóm chỉ trỏ bằng khóa. */
    static QuestionItem item(CreateQuestion r, Origin o) {
        if (r.groupId() != null) {
            return blank(new Origin(o.sheet(), o.line(), "groupId", Msg.of("import_group_foreign")));
        }
        List<ChoiceItem> choices = r.choices() == null ? null : r.choices().stream()
                .map(c -> c == null ? null : new ChoiceItem(c.label(), c.content(), c.contentHtml(), null, c.isCorrect(), c.explanation())).toList();
        return new QuestionItem(null, null, r.type(), r.variant(), r.sortOrder(), r.prompt(), r.promptHtml(), choices, r.payload(), r.answerKey(),
                r.explanation(), r.grammarElementCodes(), r.topicTags(), r.skill(), r.instruction(), r.transcriptExcerpt(), null, o);
    }

    static QuestionItem blank(Origin o) {
        return new QuestionItem(null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, o);
    }

    // ---- Phần, Nhóm ----

    private static GroupItem group(SourceRow sr, boolean part) {
        var cells = cells(sr);
        String key = cells.get(ExcelColumns.G_KEY);
        try {
            if (sr.error() != null) {
                throw new RowException("row", sr.error().code(), sr.error().args());
            }
            if (key == null) {
                throw new RowException(ExcelColumns.G_KEY, "not_blank");
            }
            JsonNode layout = null;
            String layoutCell = cells.get(ExcelColumns.LAYOUT);
            if (layoutCell != null) {
                try {
                    layout = DATA_MAPPER.readTree(layoutCell);
                } catch (JsonProcessingException e) {
                    throw new RowException(ExcelColumns.LAYOUT, "import_json_syntax");
                }
            }
            return new GroupItem(key, part ? null : cells.get(ExcelColumns.G_PART), cells.get(ExcelColumns.TITLE), cells.get(ExcelColumns.INSTRUCTION),
                    cells.get(ExcelColumns.PASSAGE), cells.get(ExcelColumns.TRANSCRIPT), cells.get(ExcelColumns.AUDIO), cells.get(ExcelColumns.VIDEO),
                    cells.get(ExcelColumns.YOUTUBE), number(cells, ExcelColumns.VIDEO_SEC, 1), layout, number(cells, ExcelColumns.PLAY_LIMIT, 1),
                    number(cells, ExcelColumns.G_ORDER, 0), new Origin(sr.sheet(), sr.line(), null, null));
        } catch (RowException e) {
            return new GroupItem(key, null, null, null, null, null, null, null, null, null, null, null, null,
                    new Origin(sr.sheet(), sr.line(), e.field(), e.msg()));
        }
    }

    // ---- ô ghép ----

    /** Ảnh lựa chọn: mã|mô tả|cỡ|vị trí; cỡ, vị trí trống thì theo mặc định (MD, center). Đúng sai của mã, cỡ do bộ kiểm gói báo. */
    static Image image(String column, String cell) {
        List<String> f = fields(cell, 4);
        if (f.get(0).isEmpty()) {
            throw new RowException(column, "import_image_format");
        }
        if (f.size() < 2 || f.get(1).isEmpty()) {
            throw new RowException(column, "import_image_needs_alt");
        }
        return new Image(mediaRef(f.get(0)), f.get(1), upper(f, 2), f.size() > 3 && !f.get(3).isEmpty() ? f.get(3).toLowerCase(Locale.ROOT) : null);
    }

    static String imageCell(Image img) {
        return String.join("|", img.media(), img.alt(), img.size() == null ? "MD" : img.size(), img.pos() == null ? "center" : img.pos());
    }

    /** Media của câu: mỗi dòng mã|vai trò|cỡ|mô tả (mô tả có thể chứa |). */
    static List<MediaItem> media(String cell) {
        if (cell == null) {
            return null;
        }
        List<MediaItem> out = new ArrayList<>();
        for (String line : cell.split("\\R")) {
            if (line.isBlank()) {
                continue;
            }
            List<String> f = fields(line, 4);
            String role = upper(f, 1);
            if (f.get(0).isEmpty() || (role != null && !ROLES.contains(role))) {
                throw new RowException(ExcelColumns.MEDIA, "import_media_line");
            }
            out.add(new MediaItem(mediaRef(f.get(0)), role == null ? "INLINE" : role, upper(f, 2), f.size() > 3 ? blankToNull(f.get(3)) : null));
        }
        return out;
    }

    static String mediaCell(List<MediaItem> media) {
        return media.stream().map(m -> String.join("|", m.media(), m.role(), m.size() == null ? "MD" : m.size(), m.alt() == null ? "" : m.alt()))
                .collect(Collectors.joining("\n"));
    }

    /** Mã m42 viết hoa lại; tên file giữ nguyên chữ hoa, thường. */
    private static String mediaRef(String ref) {
        return MediaFiles.isFile(ref) ? ref : ref.toUpperCase(Locale.ROOT);
    }

    // ---- tiện ích ----

    private static RowCells cells(SourceRow sr) {
        var cells = new RowCells();
        sr.cells().forEach(cells::put);
        return cells;
    }

    private static Integer number(RowCells cells, String column, int min) {
        String v = cells.get(column);
        if (v == null) {
            return null;
        }
        try {
            int n = Integer.parseInt(v.strip());
            if (n >= min) {
                return n;
            }
        } catch (NumberFormatException ignored) {
            // báo lỗi bên dưới
        }
        throw new RowException(column, "import_integer_min", min);
    }

    private static List<String> fields(String cell, int limit) {
        return Arrays.stream(cell.split("\\|", limit)).map(String::strip).toList();
    }

    private static String upper(List<String> f, int i) {
        return f.size() > i && !f.get(i).isEmpty() ? f.get(i).toUpperCase(Locale.ROOT) : null;
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s;
    }
}
