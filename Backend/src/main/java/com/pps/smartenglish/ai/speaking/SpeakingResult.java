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
 * Câu phản xạ nói (D-183) có reflex (thời gian phản xạ, "đúng ý"); overall chỉ có sau khi job chấm bộ xong, trước đó câu chờ điểm.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record SpeakingResult(String status, String reason, String transcript, Bands bands, Double overall, Fluency fluency,
                             Double pronunciationScore, List<WrongWord> mispronounced, String feedback, List<Suggestion> suggestions,
                             Integer scorePercent, List<Criterion> criteria, Reflex reflex) {

    public record Bands(double pronunciation, double fluency, double lexical, double grammar) {}

    /** code: GV, DM hoặc P; percent 0..100. */
    public record Criterion(String code, String name, int percent) {}

    /**
     * speed: FAST, NORMAL, SLOW theo ngưỡng cấu hình (đi kèm để web không phải đoán); meaning: RIGHT, PARTIAL, WRONG khi Cam đã chấm;
     * meaningNote: một câu nhận xét, hoặc lý do chưa chấm "đúng ý". Phản xạ chỉ là chỉ số thông tin, không vào điểm (Q-17).
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Reflex(Integer ms, String speed, int fastBelowMs, int slowAboveMs, String meaning, String meaningNote) {}

    public SpeakingResult(String status, String reason, String transcript, Bands bands, Double overall, Fluency fluency,
                          Double pronunciationScore, List<WrongWord> mispronounced, String feedback, List<Suggestion> suggestions) {
        this(status, reason, transcript, bands, overall, fluency, pronunciationScore, mispronounced, feedback, suggestions, null, null, null);
    }

    public SpeakingResult(String status, String reason, String transcript, Bands bands, Double overall, Fluency fluency,
                          Double pronunciationScore, List<WrongWord> mispronounced, String feedback, List<Suggestion> suggestions,
                          Integer scorePercent, List<Criterion> criteria) {
        this(status, reason, transcript, bands, overall, fluency, pronunciationScore, mispronounced, feedback, suggestions, scorePercent, criteria, null);
    }

    public static SpeakingResult unclear(String reason) {
        return new SpeakingResult(SpeakingSubmission.UNCLEAR, reason, null, null, null, null, null, null, null, null);
    }
}
