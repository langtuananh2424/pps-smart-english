package com.pps.smartenglish.exercise.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;

/** Ảnh gắn vào câu hỏi (D-134): cỡ hiển thị là phần trăm khung, mỗi ảnh mỗi câu một cỡ. */
public final class QuestionMediaDtos {

    private QuestionMediaDtos() {}

    public record MediaInput(@NotNull(message = "{required}") Long assetId,
                             @NotNull(message = "{required}") @Pattern(regexp = "INLINE|DIAGRAM", message = "{question_pattern_invalid}") String role,
                             @NotNull(message = "{required}") @Pattern(regexp = "SM|MD|LG|FULL", message = "{question_pattern_invalid}") String displaySize,
                             @NotBlank(message = "{not_blank}") @Size(max = 300, message = "{text_max}") String altText) {}

    /** Thay toàn bộ danh sách ảnh của câu; thứ tự trong mảng là thứ tự hiển thị. */
    public record ReplaceMedia(@NotNull(message = "{required}") List<@Valid @NotNull(message = "{required}") MediaInput> items) {}

    public record QuestionMediaView(Long assetId, String url, int width, int height, String role, String displaySize,
                                    String altText) {}
}
