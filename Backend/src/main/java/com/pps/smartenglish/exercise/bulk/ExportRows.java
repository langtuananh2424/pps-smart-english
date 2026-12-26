package com.pps.smartenglish.exercise.bulk;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.pps.smartenglish.exercise.bulk.ExcelRows.DataCell;
import com.pps.smartenglish.exercise.domain.Question;
import com.pps.smartenglish.exercise.domain.QuestionChoice;
import com.pps.smartenglish.exercise.domain.QuestionGroup;
import com.pps.smartenglish.exercise.domain.TopicTag;
import com.pps.smartenglish.exercise.dto.BankPackage.ChoiceItem;
import com.pps.smartenglish.exercise.dto.BankPackage.Image;
import com.pps.smartenglish.exercise.dto.BankPackage.MediaItem;
import com.pps.smartenglish.exercise.dto.QuestionMediaDtos.MediaInput;
import java.io.UncheckedIOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Element;
import org.jsoup.nodes.TextNode;

/**
 * Câu, Phần, Nhóm đang lưu thành ô Excel cho file xuất (bulk-import-spec 9). Câu ưu tiên cột riêng của dạng (dễ sửa); câu mà cột riêng
 * không diễn tả được thì dùng cột "Dữ liệu (JSON)". BankExportService kiểm lại cả hai bằng cách nhập thử.
 */
final class ExportRows {

    private ExportRows() {}

    private static final JsonMapper JSON = JsonMapper.builder().serializationInclusion(JsonInclude.Include.NON_NULL).build();

    /** Dữ liệu đã đọc sẵn của một câu. */
    record StoredQuestion(Question question, List<QuestionChoice> choices, List<String> tagCodes, List<MediaInput> media, String groupKey) {}

    /** Ô chung (khóa, nhóm, thứ tự, giải thích, thẻ, kỹ năng, media) cộng ô riêng của dạng, hoặc cột JSON nếu json = true. */
    static Map<String, String> questionCells(ImportTemplate template, StoredQuestion s, boolean json) {
        Question q = s.question();
        Map<String, String> m = new LinkedHashMap<>();
        m.put(ExcelColumns.KEY, q.getExternalKey());
        put(m, ExcelColumns.GROUP, s.groupKey());
        m.put(ExcelColumns.ORDER, String.valueOf(q.getSortOrder()));
        Optional<Map<String, String>> own = json || q.getInstruction() != null || q.getTranscriptExcerpt() != null ? Optional.empty()
                : template.exportCells(exportQuestion(s));
        if (own.isPresent()) {
            m.putAll(own.get());
        } else {
            m.put(ExcelColumns.PROMPT, q.getPromptHtml() != null ? q.getPromptHtml() : q.getPrompt());
            put(m, ExcelColumns.VARIANT, q.getVariant());
            m.put(ExcelColumns.DATA, data(s));
        }
        put(m, ExcelColumns.EXPLAIN, q.getExplanation());
        put(m, ExcelColumns.TAGS, String.join(", ", s.tagCodes()));
        put(m, ExcelColumns.TOPIC_TAGS, q.getTopicTags().stream().map(t -> TopicTag.valueOf(t).label()).collect(Collectors.joining(", ")));
        put(m, ExcelColumns.SKILL, q.getSkill());
        put(m, ExcelColumns.MEDIA, ExcelRows.mediaCell(s.media().stream()
                .map(i -> new MediaItem("M" + i.assetId(), i.role(), i.displaySize(), i.altText())).toList()));
        return m;
    }

    /** Lựa chọn dạng ảnh + chữ (D-196) được tách thành ảnh và chữ cho cột "Ảnh A"; HTML khác giữ nguyên (sẽ đi cột JSON). */
    static ExportQuestion exportQuestion(StoredQuestion s) {
        Question q = s.question();
        List<ChoiceItem> choices = s.choices().stream().map(ExportRows::friendlyChoice).toList();
        return new ExportQuestion(q.getType().name(), q.getVariant(), q.getPrompt(), q.getPromptHtml(), q.getPayload(), q.getAnswerKey(), choices);
    }

    private static ChoiceItem friendlyChoice(QuestionChoice c) {
        String explanation = c.getExplanation();
        if (c.getContentHtml() == null) {
            return new ChoiceItem(c.getLabel(), c.getContent(), null, null, c.isCorrect(), explanation);
        }
        var body = Jsoup.parseBodyFragment(c.getContentHtml()).body();
        var nodes = body.childNodes();
        if (!nodes.isEmpty() && nodes.get(0) instanceof Element img && "img".equals(img.tagName()) && img.hasAttr("data-asset-id")
                && nodes.stream().skip(1).allMatch(n -> n instanceof TextNode)) {
            String text = nodes.stream().skip(1).map(n -> ((TextNode) n).getWholeText()).collect(Collectors.joining()).strip();
            Image image = new Image("M" + img.attr("data-asset-id"), img.attr("alt"), emptyToNull(img.attr("data-size")),
                    emptyToNull(img.attr("data-pos")));
            return new ChoiceItem(c.getLabel(), text, null, image, c.isCorrect(), explanation);
        }
        return new ChoiceItem(c.getLabel(), null, c.getContentHtml(), null, c.isCorrect(), explanation);
    }

    /** Cột JSON giữ nguyên HTML của lựa chọn để nhập lại ra đúng bản đang lưu. */
    private static String data(StoredQuestion s) {
        Question q = s.question();
        List<ChoiceItem> choices = s.choices().isEmpty() ? null : s.choices().stream()
                .map(c -> new ChoiceItem(c.getLabel(), c.getContent(), c.getContentHtml(), null, c.isCorrect(), c.getExplanation())).toList();
        try {
            return JSON.writeValueAsString(new DataCell(q.getPayload(), q.getAnswerKey(), choices, q.getInstruction(), q.getTranscriptExcerpt()));
        } catch (JsonProcessingException e) {
            throw new UncheckedIOException(e);
        }
    }

    static Map<String, String> groupCells(QuestionGroup g, String partKey) {
        Map<String, String> m = new LinkedHashMap<>();
        m.put(ExcelColumns.G_KEY, g.getExternalKey());
        put(m, ExcelColumns.G_PART, partKey);
        put(m, ExcelColumns.TITLE, g.getTitle());
        put(m, ExcelColumns.INSTRUCTION, g.getInstruction());
        put(m, ExcelColumns.PASSAGE, g.getPassageHtml());
        put(m, ExcelColumns.TRANSCRIPT, g.getTranscriptHtml());
        put(m, ExcelColumns.AUDIO, g.getAudioAssetId() == null ? null : "M" + g.getAudioAssetId());
        put(m, ExcelColumns.PLAY_LIMIT, g.getPlayLimit() == null ? null : String.valueOf(g.getPlayLimit()));
        put(m, ExcelColumns.VIDEO, g.getVideoAssetId() == null ? null : "M" + g.getVideoAssetId());
        put(m, ExcelColumns.YOUTUBE, g.getVideoYoutubeId());
        put(m, ExcelColumns.VIDEO_SEC, g.getVideoDurationSec() == null ? null : String.valueOf(g.getVideoDurationSec()));
        put(m, ExcelColumns.LAYOUT, g.getLayout() == null || g.getLayout().isNull() ? null : g.getLayout().toString());
        m.put(ExcelColumns.G_ORDER, String.valueOf(g.getSortOrder()));
        return m;
    }

    private static void put(Map<String, String> m, String column, String value) {
        if (value != null && !value.isEmpty()) {
            m.put(column, value);
        }
    }

    private static String emptyToNull(String s) {
        return s == null || s.isEmpty() ? null : s;
    }
}
