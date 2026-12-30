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
import com.pps.smartenglish.placement.domain.CefrLevel;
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

    /** fullName, phone do PlacementContact kiểm; linkToken vắng = đường mặc định. */
    public record StartRequest(@NotNull(message = "{required}")
                               @JsonDeserialize(using = TestIdDeserializer.class) Long testId,
                               String fullName, String phone, @Size(max = 200, message = "{text_max}") String linkToken) {
        @Override
        public String toString() {
            return "StartRequest[testId=" + testId + "]"; // không để số điện thoại vào log
        }
    }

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
                           Integer audioDurationMs, String audioUrl, Long partId, JsonNode layout) {
        public GroupOut withoutAudioUrl() {
            return new GroupOut(id, title, instruction, passageHtml, sortOrder, hasAudio, audioDurationMs, null, partId, layout);
        }
    }

    /**
     * guestToken chỉ có ở lần tạo lượt của khách (server chỉ lưu hash). live = lượt qua ca thi: chỉ có attemptId,
     * guestToken, live; đề lấy theo từng phần.
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Started(Long attemptId, String guestToken, String title, Instant startedAt, Instant deadlineAt,
                          Integer timeLimitSec, Long remainingSec, JsonNode draftAnswers, List<QuestionOut> questions,
                          List<GroupOut> groups, boolean live) {

        public static Started live(Long attemptId, String guestToken) {
            return new Started(attemptId, guestToken, null, null, null, null, null, null, null, null, true);
        }

        @Override
        public String toString() {
            return "Started[attemptId=" + attemptId + "]";
        }
    }

    public record Progress(long remainingSec) {}

    /** correct là tổng điểm câu (có thể lẻ do chấm từng phần). */
    public record SkillResult(BigDecimal correct, int total, BigDecimal percent, BigDecimal band, CefrLevel level) {}

    public record CourseRef(Long courseId, String slug, String title) {}

    public record ManualSkill(BigDecimal band, Integer percent, CefrLevel level, String comment) {}

    /** pendingSkills, manualSkills rỗng với lượt thường; còn kỹ năng chờ chấm thì overallBand, overallLevel null. */
    public record Result(Long attemptId, Long testId, String testTitle, String kind, Instant submittedAt,
                         Map<String, SkillResult> skills, BigDecimal overallBand, CefrLevel overallLevel,
                         CourseRef recommendedCourse, List<String> pendingSkills, Map<String, ManualSkill> manualSkills,
                         boolean partial) {}

    public record Submitted(boolean submitted, Result result) {}

    /**
     * status: IN_PROGRESS hoặc SUBMITTED (xong mọi phần); result có khi đã xong ít nhất một phần tự chấm; live chỉ có ở
     * lượt qua ca thi.
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record AttemptState(String status, long remainingSec, Result result, PlacementLiveDtos.Live live) {}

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

    public record LevelRuleInput(
            @NotNull(message = "{required}") @Pattern(regexp = "LISTENING|READING|GRAMMAR|WRITING|SPEAKING", message = "{placement_level_skill_invalid}") String skill,
            @NotNull(message = "{required}") @DecimalMin(value = "0", message = "{placement_percent_range}")
            @DecimalMax(value = "100", message = "{placement_percent_range}") BigDecimal minPercent,
            @NotNull(message = "{required}") @Pattern(regexp = "PRE_A1|A1|A2|B1|B2|C1|C2", message = "{placement_level_invalid}") String level) {}

    public record ReplaceLevelRules(@NotNull(message = "{required}") @Size(max = 60, message = "{items_max}")
            List<@Valid @NotNull(message = "{required}") LevelRuleInput> rules) {}

    public record LevelRuleView(String skill, int minPercent, CefrLevel level) {}

    public record LevelCourseInput(
            @NotNull(message = "{required}") @Pattern(regexp = "PRE_A1|A1|A2|B1|B2|C1|C2", message = "{placement_level_invalid}") String level,
            @JsonDeserialize(using = TestIdDeserializer.class) Long courseId) {}

    public record ReplaceLevelCourses(@NotNull(message = "{required}") @Size(max = 7, message = "{items_max}")
            List<@Valid @NotNull(message = "{required}") LevelCourseInput> courses) {}

    public record LevelCourseView(CefrLevel level, Long courseId, String courseTitle) {}
}
