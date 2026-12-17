package com.pps.smartenglish.exercise.listening;

import com.pps.smartenglish.exercise.listening.ListeningDtos.RuleView;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * Quy tắc đạt của Luyện ép (D-142, D-210, D-222): theo cả bài HOẶC theo part, không cả hai. Đạt là tích lũy qua các lượt và không mất
 * khi lượt sau thấp hơn. Hàm thuần để dùng cho kết quả và bảng tiến độ giáo viên. required = các part còn câu hiệu lực (khóa null =
 * câu không thuộc nhóm), danh sách lượt luôn theo id tăng dần.
 */
final class ForcedPass {

    /** Số câu đúng và số câu của một part. */
    record Part(int correct, int total) {}

    /** Một lượt đã nộp. parts theo mã part hiệu lực; khóa null = câu không thuộc nhóm nào (chỉ tính vào tổng). */
    record Attempt(long id, long userId, boolean partRetry, Map<Long, Part> parts) {}

    /** Kết quả mới nhất của từng part. allDone: mọi part còn câu đều đã có kết quả. correct/total gồm cả part chưa làm (0 đúng). */
    record Snapshot(Map<Long, Part> latest, boolean allDone, int correct, int total) {}

    private ForcedPass() {}

    /** Gộp theo thứ tự lượt: lượt sau ghi đè part của lượt trước. counts = số câu hiệu lực của từng part, dùng cho part chưa làm. */
    static Snapshot snapshot(Collection<Attempt> attempts, Map<Long, Integer> counts) {
        Map<Long, Part> latest = new HashMap<>();
        attempts.forEach(a -> latest.putAll(a.parts()));
        return snapshotOf(latest, counts);
    }

    private static Snapshot snapshotOf(Map<Long, Part> latest, Map<Long, Integer> counts) {
        int correct = 0;
        int total = 0;
        boolean all = !counts.isEmpty();
        for (var e : counts.entrySet()) {
            Part p = latest.get(e.getKey());
            all &= p != null;
            correct += p == null ? 0 : p.correct();
            total += p == null ? e.getValue() : p.total();
        }
        return new Snapshot(latest, all, correct, total);
    }

    /** Đạt theo số mới nhất của từng part (bảng giáo viên). */
    static boolean passedNow(RuleView rule, Collection<Attempt> attempts, Map<Long, Integer> counts) {
        return passedOn(rule, snapshot(attempts, counts), counts.keySet());
    }

    private static boolean passedOn(RuleView rule, Snapshot s, Set<Long> required) {
        if (!rule.byPart()) {
            return s.allDone() && atLeast(s.correct(), s.total(), rule.passPctTotal());
        }
        return rule.groupThresholds().stream().allMatch(t -> {
            Part p = s.latest().get(t.groupId());
            return !required.contains(t.groupId()) || p != null && atLeast(p.correct(), p.total(), t.passPct());
        });
    }

    /**
     * Đã đạt chưa, tích lũy qua các lượt (của một học viên) và không mất. Theo cả bài: tại một lượt nào đó, khi đã đủ mọi part, tổng đúng theo
     * lượt mới nhất của từng part đạt ngưỡng. Theo part: mọi part có ngưỡng đều từng đạt ở lượt nào đó; part hết câu hiệu lực thì bỏ qua.
     */
    static boolean passedEver(RuleView rule, Collection<Attempt> attempts, Map<Long, Integer> counts) {
        if (rule.byPart()) {
            return rule.groupThresholds().stream().allMatch(t -> !counts.containsKey(t.groupId()) || partPassedEver(t.groupId(), t.passPct(), attempts));
        }
        Map<Long, Part> latest = new HashMap<>();
        for (Attempt a : attempts) {
            latest.putAll(a.parts());
            if (passedOn(rule, snapshotOf(latest, counts), counts.keySet())) {
                return true;
            }
        }
        return false;
    }

    /** Part từng đạt ngưỡng pct ở lượt nào đó. */
    static boolean partPassedEver(Long partId, int pct, Collection<Attempt> attempts) {
        return attempts.stream().map(a -> a.parts().get(partId)).anyMatch(p -> p != null && atLeast(p.correct(), p.total(), pct));
    }

    /** correct/total >= pct/100 bằng số nguyên, không làm tròn nên 69,9% không bị tính thành 70%. */
    static boolean atLeast(int correct, int total, int pct) {
        return total > 0 && (long) correct * 100 >= (long) pct * total;
    }
}
