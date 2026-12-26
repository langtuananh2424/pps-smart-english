package com.pps.smartenglish.exercise.listening;

import com.fasterxml.jackson.annotation.JsonInclude;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;

/** FR-EX-10, D-135, D-136: DTO âm thanh, luật Luyện ép và kết quả Luyện ép. */
public final class ListeningDtos {

    private ListeningDtos() {}

    /** Audio của CMS: không có url (nghe thử qua phát lượt như học viên), không lộ key. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record AudioFile(Long id, String mime, long sizeBytes, Integer durationMs) {}

    public record AudioComplete(Integer durationMs) {}

    public record ThresholdInput(@NotNull(message = "{required}") Long groupId, @NotNull(message = "{required}") @Min(value = 1, message = "{question_value_min}") @Max(value = 100, message = "{question_value_max}") Integer passPct) {}

    /**
     * Trường null = giữ giá trị hiện có (hoặc mặc định cấu hình). Ngưỡng đạt chọn MỘT trong hai (D-142): passPctTotal (cả bài) hoặc
     * groupThresholds khác rỗng (theo part), đặt cả hai thì 400 threshold_conflict. Đặt kiểu này thì kiểu kia bị bỏ; groupThresholds
     * null và passPctTotal null = giữ nguyên; danh sách rỗng = bỏ ngưỡng theo part (về cả bài).
     */
    public record RuleInput(@Min(value = 1, message = "{question_value_min}") Integer playLimit, @Min(value = 1, message = "{question_value_min}") @Max(value = 100, message = "{question_value_max}") Integer passPctTotal, @Min(value = 1, message = "{question_value_min}") Integer hintEveryN,
                            @Min(value = 1, message = "{question_value_min}") Integer wrongThreshold, @Size(max = 50, message = "{items_max}") List<@NotNull(message = "{required}") @Valid ThresholdInput> groupThresholds) {}

    /**
     * ruleId null = chưa có dòng luật, đang dùng mặc định cấu hình. thresholdMode TOTAL: đạt theo passPctTotal; PART: đạt khi mọi part
     * trong groupThresholds đạt, passPctTotal bị bỏ qua (D-142).
     */
    public record RuleView(Long ruleId, int playLimit, int passPctTotal, int hintEveryN, int wrongThreshold,
                           List<ThresholdInput> groupThresholds, String thresholdMode) {

        public boolean byPart() {
            return !groupThresholds.isEmpty();
        }

        public Integer thresholdOf(Long groupId) {
            return groupThresholds.stream().filter(t -> t.groupId().equals(groupId)).map(ThresholdInput::passPct).findFirst().orElse(null);
        }
    }

    /** playNo, remaining null khi chế độ không đếm (FREE) hoặc không giới hạn. url ký ngắn hạn, không lộ key (NFR-SEC-02). */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record PlayGrant(String playbackMode, Integer playNo, Integer playLimit, Integer remaining, String url, Instant expiresAt) {}

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record PlayState(int playNo, boolean completed, Integer playLimit, Integer remaining) {}

    /**
     * Kết quả chế độ Luyện ép: chỉ số câu đúng, không có đáp án từng câu. correctCount/totalCount/percent là của riêng lượt này;
     * passed tích lũy qua các lượt (D-210). hardQuestions null = chưa part nào đến mốc hintEveryN lượt; có mặt (kể cả rỗng) thì
     * học viên chọn câu xem script.
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record ForcedResult(int correctCount, int totalCount, int percent, Integer passPct, Boolean passed, List<PartResult> parts,
                               boolean partRetry, int attemptNo, int hintEveryN, List<HardQuestion> hardQuestions,
                               boolean byPart, boolean allDone, Integer overallCorrect, Integer overallTotal) {}

    /**
     * D-224: trạng thái nộp theo part trước khi bắt đầu lượt (tính trên mọi lượt đã nộp). byPart: bài nộp và chấm từng part. passed null khi
     * chưa đủ part và chưa từng đạt; overallCorrect/overallTotal chỉ có khi allDone; passPct chỉ có khi luật theo cả bài.
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record ForcedPartsView(boolean byPart, boolean allDone, Boolean passed, Integer overallCorrect, Integer overallTotal, Integer passPct,
                                  List<PartResult> parts) {}

    /** D-224: gợi ý soạn sẵn của Cam cho bài Đọc; không kèm mã hay số thứ tự câu. */
    public record ForcedHints(List<String> hints) {}

    /**
     * Mọi part còn câu hiệu lực. passPct, passed chỉ có khi luật theo part (D-142); passed tích lũy. done false: chưa nộp lần nào, không có
     * correct (total là số câu hiệu lực). inAttempt false: part không có trong lượt này, correct/total là của lượt gần nhất có part ấy.
     * attemptNo: số lượt đã nộp có part này.
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record PartResult(Long groupId, String title, Integer correct, int total, Integer passPct, Boolean passed, boolean inAttempt,
                             boolean done, int attemptNo) {}

    /** D-143: tiến độ Luyện ép của một người nhận bài giao (cho giáo viên), không có điểm (D-142). */
    public record ForcedProgress(int attemptCount, long latestAttemptId, int latestCorrect, int latestTotal, boolean latestPassed,
                                 boolean everPassed) {}

    /** hasScript: câu có script riêng hoặc part có script; bài Đọc không có. */
    public record HardQuestion(Long questionId, String prompt, long wrongCount, boolean hasScript) {}

    /** Đúng một trong text (script của câu) hoặc html (script của nhóm, đã làm sạch). */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record ScriptView(Long questionId, String text, String html) {}
}
