package com.pps.smartenglish.exercise.dto;

import com.pps.smartenglish.shared.error.Msg;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;

/**
 * Gói nhập chuẩn "pps-bank/1" (D-195): cây Phần, Nhóm, Câu. Mọi nguồn (JSON, Excel, Dán nhanh) chuyển về gói này rồi dùng chung bộ kiểm
 * và ghi. Tên trường theo request của CMS (CreateGroup, CreateQuestion); tham chiếu giữa các tầng bằng key, media bằng mã "M{id}".
 * Danh sách null hoặc thiếu được coi là rỗng.
 */
public record BankPackage(String format, List<GroupItem> parts, List<GroupItem> groups, List<QuestionItem> questions) {

    public static final String FORMAT = "pps-bank/1";

    /** Gói chỉ có câu, không khóa, không nhóm: đầu ra của Dán nhanh. */
    public static BankPackage ofQuestions(List<QuestionItem> questions) {
        return new BankPackage(FORMAT, List.of(), List.of(), questions);
    }

    public List<GroupItem> partList() {
        return parts == null ? List.of() : parts;
    }

    public List<GroupItem> groupList() {
        return groups == null ? List.of() : groups;
    }

    public List<QuestionItem> questionList() {
        return questions == null ? List.of() : questions;
    }

    /**
     * Phần hoặc Nhóm (Phần là nhóm cấp trên). part: khóa của Phần cha, chỉ dùng ở groups[]. audio/video: mã media "M{id}";
     * youtube: mã hoặc link; layout: đối tượng bố cục như CMS (D-154). origin: vị trí dòng Excel (không đọc từ JSON).
     */
    public record GroupItem(String key, String part, String title, String instruction, String passageHtml, String transcriptHtml,
                            String audio, String video, String youtube, Integer videoDurationSec, JsonNode layout, Integer playLimit,
                            Integer sortOrder, @JsonIgnore Origin origin) {}

    /** image: ảnh của lựa chọn (D-196), media là mã "M{id}", alt bắt buộc, size SM|MD|LG, pos center|top|bottom|left|right. */
    public record ChoiceItem(String label, String content, String contentHtml, Image image, Boolean isCorrect, String explanation) {}

    public record Image(String media, String alt, String size, String pos) {}

    /** Ảnh của câu hỏi (D-134): role INLINE|DIAGRAM, size SM|MD|LG|FULL. */
    public record MediaItem(String media, String role, String size, String alt) {}

    /** tags = mã yếu tố ngữ pháp (grammarElementCodes của CMS); group = khóa Nhóm hoặc Phần chứa câu. */
    public record QuestionItem(String key, String group, String type, String variant, Integer sortOrder, String prompt, String promptHtml,
                               List<ChoiceItem> choices, JsonNode payload, JsonNode answerKey, String explanation, List<String> tags,
                               List<String> topicTags, String skill, String instruction, String transcriptExcerpt,
                               List<MediaItem> media, @JsonIgnore Origin origin) {

        public QuestionItem withOrigin(Origin o) {
            return new QuestionItem(key, group, type, variant, sortOrder, prompt, promptHtml, choices, payload, answerKey, explanation, tags,
                    topicTags, skill, instruction, transcriptExcerpt, media, o);
        }
    }

    /** Vị trí trong file nguồn Excel/Dán nhanh (sheet, dòng) và lỗi cú pháp của chính dòng đó; JSON dùng đường dẫn mảng. */
    public record Origin(String sheet, int line, String errorField, Msg error) {}
}
