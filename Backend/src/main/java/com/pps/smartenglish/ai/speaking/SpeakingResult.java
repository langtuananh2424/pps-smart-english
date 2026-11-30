package com.pps.smartenglish.ai.speaking;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.pps.smartenglish.ai.dto.SpeakingGrade.Suggestion;
import com.pps.smartenglish.ai.speaking.SpeakingScorer.Fluency;
import com.pps.smartenglish.ai.speaking.SpeakingScorer.WrongWord;
import java.util.List;

/**
 * Output của job SPEAKING_GRADE, cũng là speaking_submissions.result. status GRADED: đủ các trường chấm;
 * UNCLEAR: chỉ có reason (too_short, too_few_words, low_confidence, too_slow), học viên được hoàn lượt và nên thu lại.
 * Câu Video phản xạ (D-177) không có bands; có scorePercent (0..100) và criteria (GV, DM, P), overall quy từ scorePercent theo bandMax
 * để mọi nơi đọc overall (điểm lượt, thống kê, bài giao) giữ nguyên.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record SpeakingResult(String status, String reason, String transcript, Bands bands, Double overall, Fluency fluency,
                             Double pronunciationScore, List<WrongWord> mispronounced, String feedback, List<Suggestion> suggestions,
                             Integer scorePercent, List<Criterion> criteria) {

    public record Bands(double pronunciation, double fluency, double lexical, double grammar) {}

    /** code: GV, DM hoặc P; percent 0..100. */
    public record Criterion(String code, String name, int percent) {}

    public SpeakingResult(String status, String reason, String transcript, Bands bands, Double overall, Fluency fluency,
                          Double pronunciationScore, List<WrongWord> mispronounced, String feedback, List<Suggestion> suggestions) {
        this(status, reason, transcript, bands, overall, fluency, pronunciationScore, mispronounced, feedback, suggestions, null, null);
    }

    public static SpeakingResult unclear(String reason) {
        return new SpeakingResult(SpeakingSubmission.UNCLEAR, reason, null, null, null, null, null, null, null, null);
    }
}
