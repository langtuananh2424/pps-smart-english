package com.pps.smartenglish.placement.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.pps.smartenglish.exercise.dto.BankResponse.ChoiceView;
import com.pps.smartenglish.exercise.dto.QuestionMediaDtos.QuestionMediaView;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/** DTO kiểm tra đầu vào. Không DTO nào của học viên/khách mang đáp án đúng. */
public final class PlacementDtos {

    private PlacementDtos() {}

    // ---- người làm bài ----

    public record TestSummary(Long id, String kind, String title, long questionCount, int timeLimitSec,
                              Map<String, Long> questionsBySkill) {}

    public record StartRequest(@NotNull(message = "{required}")
                               @JsonDeserialize(using = TestIdDeserializer.class) Long testId) {}

    // Tránh Jackson tự cắt số thực hoặc chuyển chuỗi thành id đề khác.
    public static class TestIdDeserializer extends JsonDeserializer<Long> {
        @Override
        public Long deserialize(JsonParser p, DeserializationContext ctx) throws IOException {
            if (p.currentToken() != JsonToken.VALUE_NUMBER_INT) {
                return (Long) ctx.handleUnexpectedToken(Long.class, p);
            }
            return p.getLongValue();
        }
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record QuestionOut(Long id, String skill, String type, String instruction, String prompt, String promptHtml, JsonNode payload,
                              List<ChoiceView> choices, List<QuestionMediaView> media, String variant, Long groupId) {}

    /** Bài đọc hoặc phần nghe dùng chung; audioUrl là link ký ngắn hạn. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record GroupOut(Long id, String title, String instruction, String passageHtml, int sortOrder, boolean hasAudio,
                           Integer audioDurationMs, String audioUrl, Long partId) {}

    /** guestToken chỉ có ở lần tạo lượt của khách và không lấy lại được (server chỉ lưu hash). */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Started(Long attemptId, String guestToken, String title, Instant startedAt, Instant deadlineAt, int timeLimitSec,
                          long remainingSec, JsonNode draftAnswers, List<QuestionOut> questions, List<GroupOut> groups) {}

    public record Progress(long remainingSec) {}

    /** correct là tổng điểm câu (có thể lẻ do chấm từng phần). */
    public record SkillResult(BigDecimal correct, int total, BigDecimal percent, BigDecimal band) {}

    public record CourseRef(Long courseId, String slug, String title) {}

    public record Result(Long attemptId, Long testId, String testTitle, String kind, Instant submittedAt,
                         Map<String, SkillResult> skills, BigDecimal overallBand,
                         CourseRef recommendedCourse) {}

    /** Khách: requiresLogin = true và không có result (phải đăng ký/đăng nhập rồi claim mới xem được). */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Submitted(boolean submitted, boolean requiresLogin, Result result) {}

    /** result null = chưa làm bài, giao diện mời làm. */
    public record MyPlacement(Result result, List<Result> results) {}

    /** reason: null khi có khóa; NO_PLACEMENT chưa làm bài; NO_MATCHING_COURSE không khóa nào hợp dải band. */
    public record Recommendation(CourseRef course, String reason, BigDecimal band) {}

    // ---- CMS ----

    public record ConfigView(Integer maxRetakes) {}

    public record ConfigUpdate(@Min(value = 0, message = "{placement_retakes_range}") @Max(value = 100, message = "{placement_retakes_range}") Integer maxRetakes) {}

    public record BandRuleInput(
            @NotNull(message = "{required}") @Pattern(regexp = "LISTENING|READING|GRAMMAR", message = "{placement_skill_invalid}") String skill,
            @NotNull(message = "{required}") @Min(value = 0, message = "{placement_percent_range}")
            @Max(value = 100, message = "{placement_percent_range}") Integer minPercent,
            @NotNull(message = "{required}") @DecimalMin(value = "0", message = "{placement_band_range}")
            @DecimalMax(value = "9", message = "{placement_band_range}") BigDecimal band) {}

    public record ReplaceBandRules(@NotNull(message = "{required}") @Size(max = 60, message = "{items_max}")
            List<@Valid @NotNull(message = "{required}") BandRuleInput> rules) {}

    public record BandRuleView(String skill, int minPercent, BigDecimal band) {}
}
