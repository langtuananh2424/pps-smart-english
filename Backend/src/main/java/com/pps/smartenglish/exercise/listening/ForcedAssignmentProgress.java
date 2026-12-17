package com.pps.smartenglish.exercise.listening;

import com.pps.smartenglish.exercise.listening.ListeningDtos.ForcedProgress;
import java.util.HashMap;
import java.util.LinkedHashMap;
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

    /** Theo userId; người chưa nộp lượt nào không có trong kết quả. */
    @Transactional(readOnly = true)
    public Map<Long, ForcedProgress> byUser(long bankId, long assignmentId) {
        var rule = rules.forAssignment(bankId, assignmentId);
        var live = stats.liveParts(bankId);
        var byUser = stats.attemptsOfAssignment(assignmentId).stream()
                .collect(Collectors.groupingBy(ForcedPass.Attempt::userId, LinkedHashMap::new, Collectors.toList()));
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
