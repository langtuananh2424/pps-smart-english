package com.pps.smartenglish.pronunciation.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public final class PronunciationDtos {

    private PronunciationDtos() {}

    /** bestScore null và attempts 0 khi chưa luyện. */
    public record WordProgressView(long glossaryId, boolean practiced, Integer bestScore, int attempts) {}

    /** score: điểm 0..100 máy người dùng tính (chỉ để hiển thị điểm cao nhất, không quyết định XP). */
    public record AttemptRequest(@NotNull(message = "{required}") Long glossaryId, @NotNull(message = "{required}") @Min(value = 0, message = "{question_value_min}") @Max(value = 100, message = "{question_value_max}") Integer score) {}

    /** D-242: một âm của kết quả chấm trên máy chủ, cùng dạng ScoredPhone của web (protocol.ts). */
    public record ScoredPhone(String phone, double gop, int score, String heardAs) {}

    /** D-242: kết quả chấm một từ; engineMs, totalMs để đo tốc độ (engine, và cả lượt trong máy chủ). */
    public record WordScore(int wordScore, java.util.List<ScoredPhone> phones, double deviation, long engineMs, long totalMs) {}

    /** xp: XP lượt này vừa được cộng. */
    public record AttemptResult(long glossaryId, int bestScore, int attempts, int xp) {}
}
