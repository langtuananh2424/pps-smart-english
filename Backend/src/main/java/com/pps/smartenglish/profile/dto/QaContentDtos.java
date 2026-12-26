package com.pps.smartenglish.profile.dto;

import com.pps.smartenglish.profile.domain.SelfLevel;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * #130: chữ của bộ Q&A gợi ý khóa (D-55) và bảng quy đổi trình độ tự chọn sang band (D-56). Bốn bước và mã câu trả lời cố định;
 * thứ tự các lựa chọn trong danh sách là thứ tự hiển thị.
 */
public final class QaContentDtos {

    private QaContentDtos() {}

    public record StepText(@NotBlank(message = "{required}") @Size(max = 40, message = "{text_max}") String topic,
                           @NotBlank(message = "{required}") @Size(max = 120, message = "{text_max}") String title,
                           @Size(max = 240, message = "{text_max}") String description) {}

    /** enabled false: ẩn khỏi lượt làm mới; câu trả lời đã lưu chứa mã này vẫn hợp lệ. */
    public record OptionText(@NotBlank(message = "{required}") String code,
                             @NotBlank(message = "{required}") @Size(max = 60, message = "{text_max}") String label,
                             @Size(max = 160, message = "{text_max}") String description,
                             boolean enabled) {}

    /** Thứ tự steps: trình độ, mục tiêu, band mục tiêu, thời gian và kỹ năng. */
    public record QaContent(@NotNull(message = "{required}") @Size(min = 4, max = 4, message = "{qa_steps_count}") List<@Valid @NotNull(message = "{required}") StepText> steps,
                            @NotNull(message = "{required}") List<@Valid @NotNull(message = "{required}") OptionText> selfLevels,
                            @NotNull(message = "{required}") List<@Valid @NotNull(message = "{required}") OptionText> goals,
                            @NotNull(message = "{required}") List<@Valid @NotNull(message = "{required}") OptionText> weeklyHours,
                            @NotNull(message = "{required}") List<@Valid @NotNull(message = "{required}") OptionText> skills) {}

    public record BandRow(@NotNull(message = "{required}") SelfLevel level, @NotNull(message = "{required}") BigDecimal band) {}

    public record UpdateQaConfig(@NotNull(message = "{required}") @Valid QaContent content,
                                 @NotNull(message = "{required}") List<@Valid @NotNull(message = "{required}") BandRow> selfLevelBand) {}

    /** customized false = đang dùng bản mặc định (chưa sửa hoặc vừa khôi phục). */
    public record QaConfigView(QaContent content, List<BandRow> selfLevelBand, boolean customized, Instant updatedAt) {}
}
