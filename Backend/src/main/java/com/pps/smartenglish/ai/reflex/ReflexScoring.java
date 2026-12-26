package com.pps.smartenglish.ai.reflex;

import com.pps.smartenglish.ai.dto.ReflexCriterion;
import java.util.List;
import java.util.Map;

/**
 * D-177: điểm Video phản xạ theo rubric v3 kiểu Cambridge của pps-education (GV, DM, P). Model chỉ trả checkpoint và trần do cổng
 * C1; mọi con số khác (cổng C3, C4, trần lỗi đỏ, trần "không bản ngữ", tổng) tính ở đây. Thuần, không I/O.
 */
public final class ReflexScoring {

    public static final String GV = "GV";
    public static final String DM = "DM";
    public static final String P = "P";
    public static final Map<String, String> NAMES = Map.of(GV, "Ngữ pháp và Từ vựng", DM, "Quản lý diễn ngôn", P, "Phát âm");

    private static final int CHECKPOINTS = 5;
    private static final int RED_CAP = 60; // từ 2 lỗi đỏ ngữ pháp: GV không vượt mức này (quy tắc chung §C.2)
    private static final int NON_NATIVE_CAP = 90; // bài nói: DM và P không chạm 100% (GV không bị trần này với khối 7, theo ReflexV2Task)
    private static final int DM_OVER_GV = 40; // ngữ pháp nặng thì không theo được mạch ý: DM không vượt GV + 40 (ReflexV2Scoring.applyErrorCaps)
    private static final int MIN_WORDS_SHORT = 15; // ngưỡng C3 theo ReflexV2Task GRADE_7_CAMBRIDGE; CUE và DISCUSS dùng của SHORT
    private static final int MIN_WORDS_PICTURE = 18;
    private static final int OFF_TOPIC_CAP = 20;
    private static final int SHORT_CAP = 40;

    private ReflexScoring() {}

    /** Số đo từ bản chép lời: số từ tiếng Anh nhận ra, khoảng lặng dài nhất GIỮA hai từ (im lặng đầu/cuối bài không tính). */
    public record Evidence(int words, double longestPauseSec, boolean picture) {}

    public record Scores(int gv, int dm, int p, int total) {}

    /** Bài nói: GV và DM từ checkpoint của model, P từ engine (pronPercent 0..100). */
    public static Scores speaking(ReflexCriterion gv, ReflexCriterion dm, List<String> gates, int redGrammarErrors, int pronPercent, Evidence e) {
        boolean off = gates != null && gates.contains("C1");
        int g = Math.min(percent(gv), redGrammarErrors >= 2 ? RED_CAP : 100);
        int d = Math.min(percent(dm), off ? OFF_TOPIC_CAP : 100);
        int p = Math.max(0, Math.min(100, pronPercent));
        if (e.words() < 5) {
            return scores(0, 0, 0); // dưới 5 từ nhận ra: 0% mọi tiêu chí
        }
        if (e.words() < (e.picture() ? MIN_WORDS_PICTURE : MIN_WORDS_SHORT)) { // C3: quá ngắn
            d = Math.min(d, SHORT_CAP);
            p = Math.min(p, SHORT_CAP);
        }
        if (e.longestPauseSec() >= 3) { // C4: dừng quá lâu
            d = Math.min(d, e.longestPauseSec() >= 5 ? 50 : 70);
        }
        return scores(g, Math.min(Math.min(d, NON_NATIVE_CAP), g + DM_OVER_GV), Math.min(p, NON_NATIVE_CAP));
    }

    /** Bước Viết: chỉ GV; cổng C1 trần 20%, C3 (SHORT dưới 15 từ) trần 40%, dưới 5 từ là 0%. */
    public static int writing(ReflexCriterion gv, List<String> gates, int redGrammarErrors, int words) {
        if (words < 5) {
            return 0;
        }
        int g = Math.min(percent(gv), redGrammarErrors >= 2 ? RED_CAP : 100);
        if (gates != null && gates.contains("C1")) {
            g = Math.min(g, OFF_TOPIC_CAP);
        }
        return words < 15 ? Math.min(g, SHORT_CAP) : g;
    }

    /** Trung bình cộng các tiêu chí, làm tròn XUỐNG bội số 5 (như bản gốc). */
    public static int total(int... percents) {
        double sum = 0;
        for (int v : percents) {
            sum += v;
        }
        return (int) (Math.floor(sum / percents.length / 5 + 1e-9) * 5);
    }

    /** Khoảng lặng lớn nhất giữa hai từ liên tiếp; 0 nếu dưới hai từ. */
    public static double longestPause(List<double[]> spans) {
        double longest = 0;
        for (int i = 1; i < spans.size(); i++) {
            longest = Math.max(longest, spans.get(i)[0] - spans.get(i - 1)[1]);
        }
        return longest;
    }

    private static Scores scores(int gv, int dm, int p) {
        return new Scores(gv, dm, p, total(gv, dm, p));
    }

    /** Trung bình 5 checkpoint, trần theo model. Trả sai số lượng hay giá trị là kết quả hỏng (để job chấm lại), không tự điền 0,5. */
    static int percent(ReflexCriterion c) {
        if (c == null || c.checkpoints() == null || c.checkpoints().size() != CHECKPOINTS) {
            throw new IllegalArgumentException("Exactly " + CHECKPOINTS + " checkpoints required");
        }
        double sum = 0;
        for (Double v : c.checkpoints()) {
            if (v == null || (v != 0 && v != 0.5 && v != 1)) {
                throw new IllegalArgumentException("A checkpoint must be 0, 0.5 or 1");
            }
            sum += v;
        }
        return Math.min((int) Math.round(sum / CHECKPOINTS * 100), Math.max(0, Math.min(100, c.capPercent())));
    }
}
