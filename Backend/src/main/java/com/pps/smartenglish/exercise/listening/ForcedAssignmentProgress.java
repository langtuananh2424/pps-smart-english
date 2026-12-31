package com.pps.smartenglish.exercise.listening;

import com.pps.smartenglish.exercise.listening.ListeningDtos.ForcedProgress;
import com.pps.smartenglish.exercise.listening.ListeningDtos.RuleView;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * D-143: bài giao Luyện ép cho làm lại không giới hạn. Phần này tổng hợp cho giáo viên theo từng người nhận: lượt mới nhất (số câu đúng,
 * đạt hay chưa), số lần đã làm, đã có đạt chưa (tích lũy qua các lượt theo part, D-210, D-224). Không có điểm (D-142).
 */
@Service
public class ForcedAssignmentProgress {

    private final ForcedRules rules;
    private final ListeningStatsRepository stats;

    ForcedAssignmentProgress(ForcedRules rules, ListeningStatsRepository stats) {
        this.rules = rules;
        this.stats = stats;
    }

    /** Theo id bài giao rồi userId; người chưa nộp lượt nào không có trong kết quả. bankOfAssignment: id bài giao -> id bộ. */
    @Transactional(readOnly = true)
    public Map<Long, Map<Long, ForcedProgress>> byUser(Map<Long, Long> bankOfAssignment) {
        if (bankOfAssignment.isEmpty()) {
            return Map.of();
        }
        var ruleOf = rules.forAssignments(bankOfAssignment);
        var live = stats.liveParts(new HashSet<>(bankOfAssignment.values()));
        var attempts = stats.attemptsOfAssignments(bankOfAssignment.keySet());
        Map<Long, Map<Long, ForcedProgress>> out = new HashMap<>();
        attempts.forEach((assignment, list) -> out.put(assignment,
                summarize(ruleOf.get(assignment), live.getOrDefault(bankOfAssignment.get(assignment), Map.of()), list)));
        return out;
    }

    private static Map<Long, ForcedProgress> summarize(RuleView rule, Map<Long, Integer> live, List<ForcedPass.Attempt> attempts) {
        var byUser = attempts.stream().collect(Collectors.groupingBy(ForcedPass.Attempt::userId, LinkedHashMap::new, Collectors.toList()));
        Map<Long, ForcedProgress> out = new HashMap<>();
        byUser.forEach((user, list) -> {
            // D-224: số mới nhất của từng part (part chưa làm: 0 đúng trên đủ số câu); số lượt = của part làm nhiều nhất
            var snap = ForcedPass.snapshot(list, live);
            int count = (int) list.stream().flatMap(a -> a.parts().keySet().stream()).distinct()
                    .mapToLong(part -> list.stream().filter(a -> a.parts().containsKey(part)).count()).max().orElse(0);
            out.put(user, new ForcedProgress(count, list.get(list.size() - 1).id(), snap.correct(), snap.total(),
                    ForcedPass.passedNow(rule, list, live), ForcedPass.passedEver(rule, list, live)));
        });
        return out;
    }
}
