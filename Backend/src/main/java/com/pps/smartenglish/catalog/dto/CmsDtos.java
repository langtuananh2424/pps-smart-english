package com.pps.smartenglish.catalog.dto;

import com.pps.smartenglish.catalog.domain.TopicSkill;
import com.pps.smartenglish.exercise.domain.PracticeSkill;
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
            @NotBlank @Size(max = 120) @Pattern(regexp = SLUG, message = "Chỉ gồm chữ thường, số và dấu gạch ngang") String slug,
            @NotBlank @Size(max = 200) String title,
            @Size(max = 4000) String description,
            @Size(max = 30) String targetType,
            Long categoryId,
            @Size(max = 6) List<@jakarta.validation.constraints.NotNull PracticeSkill> skills) {}

    /** skills: null giữ nguyên, rỗng = khóa toàn diện (D-247). */
    public record PatchCourse(
            @Size(max = 120) @Pattern(regexp = SLUG, message = "Chỉ gồm chữ thường, số và dấu gạch ngang") String slug,
            @Size(max = 200) @Pattern(regexp = NOT_BLANK, message = "Không được để trống") String title,
            @Size(max = 4000) String description,
            @Size(max = 30) String targetType,
            @Pattern(regexp = "WEEK|MONTH", message = "Chỉ nhận WEEK hoặc MONTH") String aiPeriod,
            @Min(0) @Max(100000) Integer aiPeriodQuota,
            Long examBankId,
            Boolean clearExamBank,
            @Min(0) @Max(100) Integer examUnlockPercent,
            @Min(0) @Max(1000) Integer examRetakes,
            @DecimalMin("0") @DecimalMax("9") BigDecimal bandFrom,
            @DecimalMin("0") @DecimalMax("9") BigDecimal bandTo,
            Boolean clearBand,
            Boolean sequential,
            Boolean ielts,
            @Min(1) @Max(100) Integer lessonCompletePercent,
            @Pattern(regexp = "SELF_PACED|CLASS_BASED", message = "Chỉ nhận SELF_PACED hoặc CLASS_BASED") String deliveryMode,
            Long thumbnailAssetId,
            Boolean clearThumbnail,
            Long categoryId,
            @Size(max = 6) List<@jakarta.validation.constraints.NotNull PracticeSkill> skills) {}

    public record CreateLevel(
            @NotBlank @Size(max = 20) String code,
            @NotBlank @Size(max = 200) String title,
            @Min(0) Integer sortOrder) {}

    public record PatchLevel(
            @Size(max = 20) @Pattern(regexp = NOT_BLANK, message = "Không được để trống") String code,
            @Size(max = 200) @Pattern(regexp = NOT_BLANK, message = "Không được để trống") String title,
            @Min(0) Integer sortOrder) {}

    public record CreateTopic(@NotBlank @Size(max = 200) String title, @Min(0) Integer sortOrder, Boolean isFreeTrial,
                             TopicSkill skill) {}

    public record PatchTopic(
            @Size(max = 200) @Pattern(regexp = NOT_BLANK, message = "Không được để trống") String title,
            @Min(0) Integer sortOrder,
            Boolean isFreeTrial,
            TopicSkill skill,
            Boolean clearSkill,
            Long chapterTestBankId,
            Boolean clearChapterTest,
            @Min(0) @Max(1000) Integer chapterTestRetakes) {}

    /** type: THEORY, VOCABULARY, GRAMMAR, SKILLS hoặc REVIEW (D-185). videoSource YOUTUBE (videoRef là mã hoặc URL) hoặc STORAGE (videoMediaId là video READY, D-171). */
    public record CreateLesson(
            @NotBlank @Pattern(regexp = "THEORY|VOCABULARY|GRAMMAR|SKILLS|REVIEW", message = "THEORY, VOCABULARY, GRAMMAR, SKILLS hoặc REVIEW") String type,
            @NotBlank @Size(max = 200) String title,
            @Min(1) Integer durationSec,
            @Min(0) Integer sortOrder,
            String videoSource,
            @Size(max = 500) String videoRef,
            Long videoMediaId) {}

    public record PatchLesson(
            @Pattern(regexp = "THEORY|VOCABULARY|GRAMMAR|SKILLS|REVIEW", message = "THEORY, VOCABULARY, GRAMMAR, SKILLS hoặc REVIEW") String type,
            @Size(max = 200) @Pattern(regexp = NOT_BLANK, message = "Không được để trống") String title,
            @Min(1) Integer durationSec,
            @Min(0) Integer sortOrder,
            String videoSource,
            @Size(max = 500) String videoRef,
            Long videoMediaId) {}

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
                             List<LessonBankSummary> banks) {}

    /** Cây đầy đủ kể cả DRAFT cho màn soạn. */
    public record CourseTree(CourseView course, List<LevelNode> levels) {}

    public record LevelNode(LevelView level, List<TopicNode> topics) {}

    /** layout: phần học của topic (FR-LMS-06); banks: mọi bộ là mục của topic, kể cả bộ không gắn bài giảng. */
    public record TopicNode(TopicView topic, List<LessonView> lessons, TopicLayout layout, List<LessonBankSummary> banks) {}
}
