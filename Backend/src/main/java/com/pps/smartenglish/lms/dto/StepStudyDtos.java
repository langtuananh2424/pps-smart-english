package com.pps.smartenglish.lms.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.catalog.steps.StepContent;
import com.pps.smartenglish.catalog.steps.StepType;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Map;

/** FR-LMS-05: phản hồi cho học viên không có đáp án; đáp án chỉ xuất hiện trong QuestionState sau lần sai thứ hai. */
public final class StepStudyDtos {
    private StepStudyDtos() {}

    /** attempt: chỉ dùng cho khách học thử (không lưu trên máy chủ). */
    public record CheckRequest(@NotBlank(message = "{required}") @Size(max = 64, message = "{text_max}") String questionId,
                               @NotNull(message = "{required}") JsonNode answer,
                               @Min(value = 1, message = "{number_min}") @Max(value = 100, message = "{number_max}") Integer attempt) {}

    /** correct null: câu tự viết (không chấm) hoặc câu đã bỏ qua. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record QuestionState(int tries, Boolean correct, boolean skipped, JsonNode answer, String hint,
                                JsonNode solution, String explanation) {}

    public record StepState(boolean passed, Map<String, QuestionState> questions) {}

    public record Step(long id, StepType type, long version, StepContent.LearnerContent content, StepState state) {}

    public record Steps(long lessonId, long version, Integer estimatedMinutes, String objective, boolean completed,
                        List<Step> steps) {}
}
