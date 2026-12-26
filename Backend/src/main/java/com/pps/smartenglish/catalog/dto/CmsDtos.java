package com.pps.smartenglish.catalog.dto;

import com.pps.smartenglish.catalog.domain.TopicSkill;
import com.pps.smartenglish.catalog.domain.PracticeSkill;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import com.pps.smartenglish.catalog.dto.SectionDtos.TopicLayout;
import com.pps.smartenglish.lessoncontent.LessonContentDtos.SubtitleInfo;
import java.math.BigDecimal;
import java.util.List;

/**
 * DTO của CMS (FR-ADM-01). PATCH: trường null = vắng mặt = giữ nguyên (nên không xóa trắng được description về null;
 * gửi chuỗi rỗng để xóa nội dung). Không có trường cha: level/topic/lesson không đổi cha.
 */
public final class CmsDtos {

    private static final String NOT_BLANK = ".*\\S.*";
    private static final String SLUG = "[a-z0-9]+(-[a-z0-9]+)*";

    private CmsDtos() {}

    // ---- yêu cầu ----

    public record CreateCourse(
            @NotBlank(message = "{not_blank}") @Size(max = 120, message = "{text_max}") @Pattern(regexp = SLUG, message = "{slug_format}") String slug,
            @NotBlank(message = "{not_blank}") @Size(max = 200, message = "{text_max}") String title,
            @Size(max = 4000, message = "{text_max}") String description,
            @Size(max = 30, message = "{text_max}") String targetType,
            Long categoryId,
            @Size(max = 6, message = "{items_max}") List<@jakarta.validation.constraints.NotNull(message = "{required}") PracticeSkill> skills) {}

    /** skills: null giữ nguyên, rỗng = khóa toàn diện (D-247). */
    public record PatchCourse(
            @Size(max = 120, message = "{text_max}") @Pattern(regexp = SLUG, message = "{slug_format}") String slug,
            @Size(max = 200, message = "{text_max}") @Pattern(regexp = NOT_BLANK, message = "{not_blank}") String title,
            @Size(max = 4000, message = "{text_max}") String description,
            @Size(max = 30, message = "{text_max}") String targetType,
            @Pattern(regexp = "WEEK|MONTH", message = "{ai_period_values}") String aiPeriod,
            @Min(value = 0, message = "{number_min}") @Max(value = 100000, message = "{number_max}") Integer aiPeriodQuota,
            Long examBankId,
            Boolean clearExamBank,
            @Min(value = 0, message = "{number_min}") @Max(value = 100, message = "{number_max}") Integer examUnlockPercent,
            @Min(value = 0, message = "{number_min}") @Max(value = 1000, message = "{number_max}") Integer examRetakes,
            @DecimalMin(value = "0", message = "{number_min}") @DecimalMax(value = "9", message = "{number_max}") BigDecimal bandFrom,
            @DecimalMin(value = "0", message = "{number_min}") @DecimalMax(value = "9", message = "{number_max}") BigDecimal bandTo,
            Boolean clearBand,
            Boolean sequential,
            Boolean ielts,
            @Min(value = 1, message = "{number_min}") @Max(value = 100, message = "{number_max}") Integer lessonCompletePercent,
            @Pattern(regexp = "SELF_PACED|CLASS_BASED", message = "{delivery_mode_values}") String deliveryMode,
            Long thumbnailAssetId,
            Boolean clearThumbnail,
            Long categoryId,
            @Size(max = 6, message = "{items_max}") List<@jakarta.validation.constraints.NotNull(message = "{required}") PracticeSkill> skills) {}

    public record CreateLevel(
            @NotBlank(message = "{not_blank}") @Size(max = 20, message = "{text_max}") String code,
            @NotBlank(message = "{not_blank}") @Size(max = 200, message = "{text_max}") String title,
            @Min(value = 0, message = "{number_min}") Integer sortOrder) {}

    public record PatchLevel(
            @Size(max = 20, message = "{text_max}") @Pattern(regexp = NOT_BLANK, message = "{not_blank}") String code,
            @Size(max = 200, message = "{text_max}") @Pattern(regexp = NOT_BLANK, message = "{not_blank}") String title,
            @Min(value = 0, message = "{number_min}") Integer sortOrder) {}

    public record CreateTopic(@NotBlank(message = "{not_blank}") @Size(max = 200, message = "{text_max}") String title, @Min(value = 0, message = "{number_min}") Integer sortOrder, Boolean isFreeTrial,
                             TopicSkill skill) {}

    public record PatchTopic(
            @Size(max = 200, message = "{text_max}") @Pattern(regexp = NOT_BLANK, message = "{not_blank}") String title,
            @Min(value = 0, message = "{number_min}") Integer sortOrder,
            Boolean isFreeTrial,
            TopicSkill skill,
            Boolean clearSkill,
            Long chapterTestBankId,
            Boolean clearChapterTest,
            @Min(value = 0, message = "{number_min}") @Max(value = 1000, message = "{number_max}") Integer chapterTestRetakes) {}

    /** type: THEORY, VOCABULARY, GRAMMAR, SKILLS hoặc REVIEW (D-185). videoSource YOUTUBE (videoRef là mã hoặc URL) hoặc STORAGE (videoMediaId là video READY, D-171). */
    public record CreateLesson(
            @NotBlank(message = "{not_blank}") @Pattern(regexp = "THEORY|VOCABULARY|GRAMMAR|SKILLS|REVIEW", message = "{lesson_type_values}") String type,
            @NotBlank(message = "{not_blank}") @Size(max = 200, message = "{text_max}") String title,
            @Min(value = 1, message = "{number_min}") Integer durationSec,
            @Min(value = 0, message = "{number_min}") Integer sortOrder,
            String videoSource,
            @Size(max = 500, message = "{text_max}") String videoRef,
            Long videoMediaId,
            @Pattern(regexp = "VIDEO|STEPS", message = "{lesson_presentation_values}") String presentation,
            @Min(value = 1, message = "{number_min}") Integer estimatedMinutes,
            @Size(max = 2000, message = "{text_max}") String learningObjective) {}

    public record PatchLesson(
            @Pattern(regexp = "THEORY|VOCABULARY|GRAMMAR|SKILLS|REVIEW", message = "{lesson_type_values}") String type,
            @Size(max = 200, message = "{text_max}") @Pattern(regexp = NOT_BLANK, message = "{not_blank}") String title,
            @Min(value = 1, message = "{number_min}") Integer durationSec,
            @Min(value = 0, message = "{number_min}") Integer sortOrder,
            String videoSource,
            @Size(max = 500, message = "{text_max}") String videoRef,
            Long videoMediaId,
            @Pattern(regexp = "VIDEO|STEPS", message = "{lesson_presentation_values}") String presentation,
            @Min(value = 1, message = "{number_min}") Integer estimatedMinutes,
            @Size(max = 2000, message = "{text_max}") String learningObjective) {}

    // ---- phản hồi ----

    public record CourseView(Long id, String slug, String title, String description, String targetType, String status,
                             String aiPeriod, int aiPeriodQuota, Long examBankId, int examUnlockPercent, int examRetakes,
                             BigDecimal bandFrom, BigDecimal bandTo, boolean sequential,
                             int lessonCompletePercent, String deliveryMode, boolean ielts,
                             Long thumbnailAssetId, String thumbnailUrl, Long categoryId, String categoryName,
                             List<PracticeSkill> skills) {}

    public record LevelView(Long id, Long courseId, String code, String title, int sortOrder, String status) {}

    public record TopicView(Long id, Long levelId, String title, int sortOrder, boolean isFreeTrial, TopicSkill skill,
                           String status, Long chapterTestBankId, int chapterTestRetakes) {}

    public record LessonBankSummary(Long id, String title, String status, String mode) {}

    /** videoUrl: link xem lại của video STORAGE (chỉ ở phản hồi một bài, null ở cây). */
    public record LessonView(Long id, Long topicId, String type, String title, Integer durationSec, int sortOrder, String status,
                             String videoSource, String videoRef, String videoUrl, List<SubtitleInfo> subtitles,
                             List<LessonBankSummary> banks, String presentation, Integer estimatedMinutes,
                             String learningObjective) {}

    /** Cây đầy đủ kể cả DRAFT cho màn soạn. */
    public record CourseTree(CourseView course, List<LevelNode> levels) {}

    public record LevelNode(LevelView level, List<TopicNode> topics) {}

    /** layout: phần học của topic (FR-LMS-06); banks: mọi bộ là mục của topic, kể cả bộ không gắn bài giảng; flashcardSets: bộ thẻ từ. */
    public record TopicNode(TopicView topic, List<LessonView> lessons, TopicLayout layout, List<LessonBankSummary> banks,
                            List<FlashcardDtos.Summary> flashcardSets) {}
}
