package com.pps.smartenglish.exercise.dto;

import com.pps.smartenglish.catalog.domain.PracticeSkill;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;

/** D-187 (FR-EX-07): đề luyện tập. skill kiểm ở service theo PracticeSkill. */
public final class PracticeSetDtos {

    private static final String LEVEL = "A1|A2|B1|B2|C1|C2";
    private static final String MODE = "PRACTICE|EXAM";

    private PracticeSetDtos() {}

    public record Create(@NotBlank(message = "{not_blank}") @Size(max = 200, message = "{text_max}") String title, @Size(max = 500, message = "{text_max}") String description, @NotBlank(message = "{not_blank}") String skill,
                         @Pattern(regexp = LEVEL, message = "{question_level_invalid}") String level,
                         @NotEmpty(message = "{question_courses_required}") List<Long> courseIds, List<Long> topicIds,
                         Long thumbnailAssetId, Boolean isTrial,
                         @Pattern(regexp = MODE, message = "{question_mode_invalid}") String mode,
                         @Min(value = 1, message = "{question_time_limit_min}") Integer timeLimitSec) {}

    /** Mọi trường tùy chọn; courseIds/topicIds có mặt thì thay toàn bộ tập cũ. clearX=true xóa trường X (không gửi kèm giá trị). */
    public record Patch(@Size(max = 200, message = "{text_max}") @Pattern(regexp = ".*\\S.*", message = "{not_blank}") String title,
                        @Size(max = 500, message = "{text_max}") String description, String skill,
                        @Pattern(regexp = LEVEL, message = "{question_level_invalid}") String level,
                        List<Long> courseIds, List<Long> topicIds, Long thumbnailAssetId, Boolean clearThumbnail, Boolean isTrial,
                        @Pattern(regexp = MODE, message = "{question_mode_invalid}") String mode,
                        @Min(value = 1, message = "{question_time_limit_min}") Integer timeLimitSec,
                        Boolean clearDescription, Boolean clearLevel, Boolean clearTimeLimit) {}

    public record CmsItem(Long id, String title, String skill, String level, String status, long questionCount, int courseCount,
                          int topicCount, String thumbnailUrl, boolean isTrial, String mode) {}

    public record CourseRef(Long id, String title) {}

    public record TopicRef(Long id, String title, Long courseId, String levelTitle) {}

    public record Detail(Long id, String title, String description, String skill, String level, String status, String mode,
                         Integer timeLimitSec, boolean isTrial, Long thumbnailAssetId, String thumbnailUrl, long questionCount,
                         List<CourseRef> courses, List<TopicRef> topics) {}

    public record TopicTag(Long id, String title) {}

    public record Mine(long attempts, Integer bestPercent, Long openAttemptId) {}

    public record LearnerItem(Long id, String title, String description, String skill, String level, String thumbnailUrl,
                              long questionCount, boolean isTrial, String mode, Integer timeLimitSec, boolean locked,
                              List<TopicTag> topics, Mine my) {}
}
