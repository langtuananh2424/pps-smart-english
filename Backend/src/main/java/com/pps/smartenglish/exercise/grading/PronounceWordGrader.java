package com.pps.smartenglish.exercise.grading;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.pps.smartenglish.exercise.domain.QuestionType;
import com.pps.smartenglish.lessoncontent.phones.IpaPhones;
import com.pps.smartenglish.pronunciation.config.PronunciationProperties;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Đọc to từ (D-240): máy khách gửi kết quả chấm phát âm {score, phones:[{phone, score, heardAs}]} mà nó nhận từ API chấm của máy chủ
 * (D-242) hoặc từ mô hình trên thiết bị (D-239). Bài nộp không kèm âm thanh nên không chấm lại được; máy chủ tự quyết đúng/sai theo ngưỡng
 * cấu hình (app.pronunciation.pass-score) và chỉ nhận kết quả khớp đúng chuỗi âm của câu, điểm cả từ khớp điểm từng âm.
 * Kiểm tra này chặn sửa tay đơn giản, không chặn được người cố ý dựng request: chấp nhận vì dạng này chỉ có ở bộ luyện tập.
 */
@Component
class PronounceWordGrader implements QuestionGrader {

    /** Điểm cả từ là trung bình điểm từng âm trước khi làm tròn (gop.ts): lệch tối đa 1 so với trung bình các điểm đã làm tròn. */
    private static final double MEAN_TOLERANCE = 1.0;

    private final PronunciationProperties props;

    PronounceWordGrader(PronunciationProperties props) {
        this.props = props;
    }

    @Override
    public QuestionType type() {
        return QuestionType.PRONOUNCE_WORD;
    }

    @Override
    public boolean isCorrect(GradingInput input, JsonNode answer) {
        Integer score = percent(answer.path("score"));
        return score != null && score >= props.passScore() && consistent(target(input), answer.path("phones"), score);
    }

    /** Sau khi nộp hiện chuỗi âm chuẩn của từ (không có đáp án cố định), kèm bản có dấu nhấn để web hiện IPA (D-241). */
    @Override
    public JsonNode correctAnswer(GradingInput input) {
        String phones = input.payload() == null ? null : JsonValues.text(input.payload().path("phones"));
        if (phones == null) {
            return null;
        }
        var out = JsonNodeFactory.instance.objectNode().put("phones", phones);
        String stressed = JsonValues.text(input.payload().path("stressedPhones"));
        return stressed == null ? out : out.put("stressedPhones", stressed);
    }

    private static List<String> target(GradingInput input) {
        String phones = input.payload() == null ? null : JsonValues.text(input.payload().path("phones"));
        return phones == null ? List.of() : List.of(phones.split(" "));
    }

    /** Âm gửi lên phải đúng thứ tự và số lượng âm của câu; heardAs (nếu có) phải là âm của bộ token IPA (D-242). */
    private static boolean consistent(List<String> target, JsonNode phones, int score) {
        if (target.isEmpty() || !phones.isArray() || phones.size() != target.size()) {
            return false;
        }
        int sum = 0;
        for (int i = 0; i < target.size(); i++) {
            JsonNode p = phones.get(i);
            Integer s = percent(p.path("score"));
            JsonNode heard = p.path("heardAs");
            boolean heardOk = heard.isMissingNode() || heard.isNull() || (heard.isTextual() && IpaPhones.PHONES.contains(heard.asText()));
            if (s == null || !target.get(i).equals(JsonValues.text(p.path("phone"))) || !heardOk) {
                return false;
            }
            sum += s;
        }
        return Math.abs((double) sum / target.size() - score) <= MEAN_TOLERANCE;
    }

    /** Số nguyên 0..100; kiểu khác hoặc ngoài khoảng thì null. */
    private static Integer percent(JsonNode n) {
        Long v = JsonValues.integer(n);
        return v == null || v < 0 || v > 100 ? null : v.intValue();
    }
}
