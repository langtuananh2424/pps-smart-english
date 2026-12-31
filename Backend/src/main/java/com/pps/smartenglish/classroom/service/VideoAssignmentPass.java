package com.pps.smartenglish.classroom.service;

import com.pps.smartenglish.classroom.config.AssignmentProperties;
import com.pps.smartenglish.classroom.domain.Assignment;
import com.pps.smartenglish.classroom.repository.AssignmentRepository;
import com.pps.smartenglish.exercise.service.AttemptPass;
import com.pps.smartenglish.shared.persistence.SqlTimes;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * D-177: bài giao của bộ có Video từ nối hoặc Video phản xạ chỉ xong khi có lượt đạt. Một chỗ duy nhất quyết định lượt nào của học
 * viên được tính (lượt đạt sớm nhất, không có thì lượt nộp mới nhất) và đã chưa đạt hay chưa, để danh sách bài giao, tiến độ bài giao,
 * tiến độ lớp và "của tôi" luôn khớp nhau. Lượt còn câu chưa có điểm chưa kết luận: không tính là chưa đạt. Mỗi hàm một truy vấn gộp
 * cho lượt đã nộp và một cho điểm đạt, không đọc từng lượt.
 */
@Component
class VideoAssignmentPass {

    /** count: số lượt đã nộp của học viên cho bài này. */
    record Pick(long userId, long attemptId, Instant submittedAt, BigDecimal score, Integer max, boolean notPassed, int count) {

        AssignmentSubmission asSubmission() {
            return new AssignmentSubmission(userId, attemptId, submittedAt, score, max);
        }
    }

    private record Att(long assignmentId, long userId, long id, Instant at, BigDecimal score, Integer max) {}

    private record Key(long assignmentId, long userId) {}

    private final AssignmentRepository assignments;
    private final AttemptPass attemptPass;
    private final AssignmentProperties props;

    VideoAssignmentPass(AssignmentRepository assignments, AttemptPass attemptPass, AssignmentProperties props) {
        this.assignments = assignments;
        this.attemptPass = attemptPass;
        this.props = props;
    }

    /** Bài làm cả bộ (không phải câu Viết/Nói, không phải Nghe ép) của bộ cần lượt đạt. */
    boolean tracked(Assignment a) {
        return !a.isAiQuestion() && !a.isForcedListening() && !attemptPass.trackedBanks(List.of(a.getBankId())).isEmpty();
    }

    /** Các bài cần lượt đạt trong danh sách, một truy vấn. */
    List<Assignment> tracked(Collection<Assignment> all) {
        Set<Long> banks = attemptPass.trackedBanks(all.stream().filter(a -> !a.isAiQuestion() && !a.isForcedListening()).map(Assignment::getBankId).distinct().toList());
        return all.stream().filter(a -> !a.isAiQuestion() && !a.isForcedListening() && banks.contains(a.getBankId())).toList();
    }

    /** Theo bài rồi theo học viên; assigns phải là các bài đã qua tracked(). */
    Map<Long, Map<Long, Pick>> byUser(Collection<Assignment> assigns) {
        Map<Long, Map<Long, Pick>> out = new HashMap<>();
        if (!assigns.isEmpty()) {
            reduce(assignments.submittedAttempts(assigns.stream().map(Assignment::getId).toList()))
                    .forEach((k, p) -> out.computeIfAbsent(k.assignmentId(), x -> new HashMap<>()).put(k.userId(), p));
        }
        return out;
    }

    Optional<Pick> of(Assignment a, long userId) {
        return Optional.ofNullable(byAssignment(List.of(a), userId).get(a.getId()));
    }

    /** Theo bài, của một học viên; assignments phải là các bài đã qua tracked(). */
    Map<Long, Pick> byAssignment(Collection<Assignment> assigns, long userId) {
        Map<Long, Pick> out = new HashMap<>();
        if (!assigns.isEmpty()) {
            reduce(assignments.submittedAttemptsOfUser(assigns.stream().map(Assignment::getId).toList(), userId)).forEach((k, p) -> out.put(k.assignmentId(), p));
        }
        return out;
    }

    /** Số người nhận chưa đạt của từng bài (bài không có ai chưa đạt không có trong map); ids phải là các bài đã qua tracked(). */
    Map<Long, Integer> notPassedCounts(Collection<Long> ids) {
        Map<Long, Integer> out = new HashMap<>();
        if (!ids.isEmpty()) {
            reduce(assignments.recipientSubmittedAttempts(ids)).forEach((k, p) -> {
                if (p.notPassed()) {
                    out.merge(k.assignmentId(), 1, Integer::sum);
                }
            });
        }
        return out;
    }

    /** Số lần làm lại còn lại khi lượt đã chưa đạt (hết hạn thì 0); null khi không phải trạng thái chưa đạt. */
    Integer retriesLeft(Pick p, Assignment a, Instant now) {
        if (!p.notPassed()) {
            return null;
        }
        return now.isAfter(a.getDueAt()) ? 0 : Math.max(0, props.videoRetryMax() - (p.count() - 1));
    }

    private Map<Key, Pick> reduce(List<Object[]> rows) {
        List<Att> atts = rows.stream().map(r -> new Att(((Number) r[0]).longValue(), ((Number) r[1]).longValue(), ((Number) r[2]).longValue(),
                SqlTimes.instant(r[3]), (BigDecimal) r[4], r[5] == null ? null : ((Number) r[5]).intValue())).toList();
        Map<Long, Boolean> passed = attemptPass.passed(atts.stream().map(Att::id).toList());
        Map<Key, List<Att>> byKey = new LinkedHashMap<>();
        atts.forEach(x -> byKey.computeIfAbsent(new Key(x.assignmentId(), x.userId()), k -> new ArrayList<>()).add(x));
        Map<Key, Pick> out = new LinkedHashMap<>();
        byKey.forEach((k, list) -> out.put(k, pick(list, passed)));
        return out;
    }

    /** Lượt đạt sớm nhất; không có thì lượt mới nhất, chưa đạt khi không lượt nào còn chờ chấm. */
    private static Pick pick(List<Att> list, Map<Long, Boolean> passed) {
        Att best = list.stream().filter(x -> Boolean.TRUE.equals(passed.get(x.id()))).findFirst().orElse(null);
        boolean pending = list.stream().anyMatch(x -> !passed.containsKey(x.id()));
        Att use = best != null ? best : list.get(list.size() - 1);
        return new Pick(use.userId(), use.id(), use.at(), use.score(), use.max(), best == null && !pending, list.size());
    }
}
