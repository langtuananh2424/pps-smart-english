package com.pps.smartenglish.pronunciation.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public final class PronunciationDtos {

    private PronunciationDtos() {}

    /** bestScore null và attempts 0 khi chưa luyện. */
    public record WordProgressView(long glossaryId, boolean practiced, Integer bestScore, int attempts) {}

    /** score: điểm 0..100 máy người dùng tính (chỉ để hiển thị điểm cao nhất, không quyết định XP). */
    public record AttemptRequest(@NotNull Long glossaryId, @NotNull @Min(0) @Max(100) Integer score) {}

    /** xp: XP lượt này vừa được cộng. */
    public record AttemptResult(long glossaryId, int bestScore, int attempts, int xp) {}
}
