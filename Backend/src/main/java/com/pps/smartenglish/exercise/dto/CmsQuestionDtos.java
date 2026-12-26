package com.pps.smartenglish.exercise.dto;

import com.pps.smartenglish.exercise.dto.QuestionMediaDtos.QuestionMediaView;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import com.pps.smartenglish.exercise.dto.QuestionGroupDtos.GroupView;
import java.util.List;
import java.util.Map;

/**
 * DTO CMS bộ câu hỏi và câu hỏi (FR-ADM-02). Khác DTO của học viên (BankResponse): ở đây CÓ answerKey và isCorrect, nên chỉ
 * được trả cho ADMIN/EDITOR. PATCH: trường vắng mặt giữ nguyên; payload, answerKey, variant gửi JSON null nghĩa là xóa.
 */
public final class CmsQuestionDtos {

    private static final String NOT_BLANK = ".*\\S.*";
    private static final String SKILL = "LISTENING|READING|GRAMMAR";
    /** Câu hỏi còn nhận WRITING, SPEAKING: chỉ đúng cho câu Viết, Nói của đề đầu vào (service kiểm). */
    private static final String QUESTION_SKILL = SKILL + "|WRITING|SPEAKING";
    private static final String PLAYBACK = "FREE|EXAM|LOCKED";

    private CmsQuestionDtos() {}

    // ---- yêu cầu ----

    public record CreateBank(@NotBlank(message = "{not_blank}") @Size(max = 200, message = "{text_max}") String title, Long lessonId, Boolean isTrial,
                             @Min(value = 1, message = "{question_time_limit_min}") Integer timeLimitSec,
                             @Pattern(regexp = "PRACTICE|EXAM", message = "{question_mode_invalid}") String mode,
                             @Pattern(regexp = PLAYBACK, message = "{question_playback_invalid}") String playbackMode,
                             @Min(value = 1, message = "{question_play_limit_min}") Integer playLimit,
                             @Min(value = 1, message = "{question_pass_pct_min}") @Max(value = 100, message = "{question_pass_pct_max}")
                             @com.fasterxml.jackson.databind.annotation.JsonDeserialize(using = StrictIntDeserializer.class) Integer passPct) {}

    public record PatchBank(@Size(max = 200, message = "{text_max}") @Pattern(regexp = NOT_BLANK, message = "{not_blank}") String title,
                            Long lessonId, Boolean clearLesson, Boolean isTrial,
                            @Min(value = 1, message = "{question_time_limit_min}") Integer timeLimitSec,
                            @Pattern(regexp = "PRACTICE|EXAM", message = "{question_mode_invalid}") String mode,
                            @Pattern(regexp = PLAYBACK, message = "{question_playback_invalid}") String playbackMode,
                            @Min(value = 1, message = "{question_play_limit_min}") Integer playLimit,
                            @Min(value = 1, message = "{question_pass_pct_min}") @Max(value = 100, message = "{question_pass_pct_max}")
                             @com.fasterxml.jackson.databind.annotation.JsonDeserialize(using = StrictIntDeserializer.class) Integer passPct,
                            @Min(value = 1, message = "{question_time_limit_min}") Integer writingTimeLimitSec,
                            /** Gửi thì thay cả bảng: khóa vắng = mặc định; vắng cả trường = giữ. */
                            Map<String, Integer> skillTimeLimits) {}

    public record CreatePlacementBank(@NotBlank(message = "{not_blank}") @Size(max = 200, message = "{text_max}") String title,
                                      @NotNull(message = "{required}") @Min(value = 1, message = "{question_time_limit_min}") Integer timeLimitSec,
                                      @Pattern(regexp = "IELTS|CEFR", message = "{placement_kind_invalid}") String kind) {}

    /** content hoặc contentHtml phải có ít nhất một (service kiểm); có contentHtml thì content do server suy ra từ HTML. */
    public record ChoiceInput(@NotBlank(message = "{not_blank}") @Size(max = 10, message = "{text_max}") String label, String content, @Size(max = 5000, message = "{text_max}") String contentHtml,
                              Boolean isCorrect, String explanation) {}

    public record CreateQuestion(
            @NotBlank(message = "{not_blank}") String type,
            @Size(max = 5000, message = "{text_max}") String prompt,
            @Size(max = 20000, message = "{text_max}") String promptHtml,
            Long groupId,
            JsonNode payload,
            JsonNode answerKey,
            @Size(max = 10, message = "{items_max}") List<@NotNull(message = "{required}") @Valid ChoiceInput> choices,
            @Size(max = 5000, message = "{text_max}") String explanation,
            @Min(value = 0, message = "{question_value_min}") Integer sortOrder,
            @Size(max = 8, message = "{items_max}") List<String> grammarElementCodes,
            @Pattern(regexp = QUESTION_SKILL, message = "{question_skill_invalid}") String skill,
            @Size(max = 300, message = "{text_max}") String instruction,
            @Size(max = 5000, message = "{text_max}") String transcriptExcerpt,
            String variant,
            @Size(max = 5, message = "{items_max}") List<String> topicTags) {}

    public record PatchQuestion(
            String type,
            @Size(max = 5000, message = "{text_max}") @Pattern(regexp = NOT_BLANK, message = "{not_blank}") String prompt,
            @Size(max = 20000, message = "{text_max}") String promptHtml,
            /** Vắng mặt = giữ; JSON null = bỏ khỏi nhóm; số = chuyển nhóm (cùng quy ước với payload/answerKey). */
            JsonNode groupId,
            JsonNode payload,
            JsonNode answerKey,
            @Size(max = 10, message = "{items_max}") List<@NotNull(message = "{required}") @Valid ChoiceInput> choices,
            @Size(max = 5000, message = "{text_max}") String explanation,
            @Min(value = 0, message = "{question_value_min}") Integer sortOrder,
            @Size(max = 8, message = "{items_max}") List<String> grammarElementCodes,
            @Pattern(regexp = QUESTION_SKILL, message = "{question_skill_invalid}") String skill,
            @Size(max = 300, message = "{text_max}") String instruction,
            /** Vắng mặt = giữ; chuỗi rỗng = xóa (về dùng script của nhóm). */
            @Size(max = 5000, message = "{text_max}") String transcriptExcerpt,
            JsonNode variant,
            @Size(max = 5, message = "{items_max}") List<String> topicTags) {}

    // ---- phản hồi ----

    public record BankView(Long id, Long topicId, Long lessonId, String title, boolean isTrial, String status, long questionCount,
                           Integer timeLimitSec, String mode, String purpose, String playbackMode, Integer playLimit,
                           int passPct, com.pps.smartenglish.catalog.domain.TopicSkill skill, boolean ielts, String placementKind,
                           Integer writingTimeLimitSec, Map<String, Integer> skillTimeLimits) {}

    public record ChoiceView(Long id, String label, String content, String contentHtml, boolean isCorrect, String explanation) {}

    /** answerVersion tăng mỗi lần đáp án thật sự đổi; regradeRequired: có bài nộp, dạng chấm lại được, chưa có run ở phiên bản này. */
    public record QuestionDetail(Long id, Long bankId, String type, String prompt, JsonNode payload, JsonNode answerKey,
                                 List<ChoiceView> choices, String explanation, int sortOrder, List<String> grammarElementCodes,
                                 int answerVersion, boolean regradeRequired, String skill, String instruction,
                                 List<QuestionMediaView> media, Long groupId, String promptHtml, String transcriptExcerpt,
                                 String variant, List<String> topicTags) {}

    public record BankDetail(BankView bank, List<QuestionDetail> questions, List<GroupView> groups,
                             List<com.pps.smartenglish.catalog.service.CatalogReferences.LessonRef> topicLessons) {}

    public record GrammarElementView(Long id, String code, String name, String colorHex, int sortOrder) {}
}
