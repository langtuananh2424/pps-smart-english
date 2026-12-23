package com.pps.smartenglish.exercise.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/** FR-EXAM-03, D-12, D-167: bảng quy đổi % điểm của kỹ năng -> band của đề thi khóa và band tính từ một lượt đã nộp. */
public final class ExamBandDtos {

    private ExamBandDtos() {}

    public record RuleInput(
            @NotNull(message = "{required}") @Pattern(regexp = "LISTENING|READING|GRAMMAR|WRITING|SPEAKING", message = "{question_band_skill_invalid}") String skill,
            @NotNull(message = "{required}") @DecimalMin(value = "0", message = "{question_value_min}") @DecimalMax(value = "100", message = "{question_value_max}") BigDecimal minPercent,
            @NotNull(message = "{required}") @DecimalMin(value = "0", message = "{question_value_min}") @DecimalMax(value = "9999", message = "{question_value_max}") @Digits(integer = 4, fraction = 1, message = "{question_band_decimals}") BigDecimal band) {}

    public record ReplaceRules(@NotNull(message = "{required}") @Size(max = 200, message = "{items_max}") List<@Valid @NotNull(message = "{required}") RuleInput> rules) {}

    public record RuleView(String skill, int minPercent, BigDecimal band) {}

    /**
     * correct: tổng điểm câu (có thể lẻ do chấm từng phần); total: số câu của kỹ năng trong đề; percent: correct / total x 100.
     * band null khi kỹ năng chưa có bảng quy đổi hoặc còn câu của kỹ năng đang chấm (D-167).
     */
    public record SkillBand(BigDecimal correct, int total, BigDecimal percent, BigDecimal band) {}

    /**
     * skills: mọi kỹ năng có câu trong đề. overall: trung bình các band kỹ năng có bảng, làm tròn 0,5 kiểu IELTS (còn chờ chốt cho
     * chương trình khác IELTS, D-105); null khi chưa có band nào hoặc còn câu đang chấm. gradingPending: còn câu AI chấm chưa xong.
     */
    public record AttemptBands(Map<String, SkillBand> skills, BigDecimal overall, boolean gradingPending) {}
}
