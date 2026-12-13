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

    public record StepText(@NotBlank(message = "Bắt buộc") @Size(max = 40, message = "Tối đa 40 ký tự") String topic,
                           @NotBlank(message = "Bắt buộc") @Size(max = 120, message = "Tối đa 120 ký tự") String title,
                           @Size(max = 240, message = "Tối đa 240 ký tự") String description) {}

    /** enabled false: ẩn khỏi lượt làm mới; câu trả lời đã lưu chứa mã này vẫn hợp lệ. */
    public record OptionText(@NotBlank(message = "Bắt buộc") String code,
                             @NotBlank(message = "Bắt buộc") @Size(max = 60, message = "Tối đa 60 ký tự") String label,
                             @Size(max = 160, message = "Tối đa 160 ký tự") String description,
                             boolean enabled) {}

    /** Thứ tự steps: trình độ, mục tiêu, band mục tiêu, thời gian và kỹ năng. */
    public record QaContent(@NotNull(message = "Bắt buộc") @Size(min = 4, max = 4, message = "Cần đúng 4 bước") List<@Valid @NotNull StepText> steps,
                            @NotNull(message = "Bắt buộc") List<@Valid @NotNull OptionText> selfLevels,
                            @NotNull(message = "Bắt buộc") List<@Valid @NotNull OptionText> goals,
                            @NotNull(message = "Bắt buộc") List<@Valid @NotNull OptionText> weeklyHours,
                            @NotNull(message = "Bắt buộc") List<@Valid @NotNull OptionText> skills) {}

    public record BandRow(@NotNull(message = "Bắt buộc") SelfLevel level, @NotNull(message = "Bắt buộc") BigDecimal band) {}

    public record UpdateQaConfig(@NotNull(message = "Bắt buộc") @Valid QaContent content,
                                 @NotNull(message = "Bắt buộc") List<@Valid @NotNull BandRow> selfLevelBand) {}

    /** customized false = đang dùng bản mặc định (chưa sửa hoặc vừa khôi phục). */
    public record QaConfigView(QaContent content, List<BandRow> selfLevelBand, boolean customized, Instant updatedAt) {}
}
