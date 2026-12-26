package com.pps.smartenglish.lms.service;

import com.pps.smartenglish.lms.api.UnitLocks;
import com.pps.smartenglish.lms.repository.UnitProgressRepository;
import com.pps.smartenglish.shared.error.ApiException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * FR-LMS-04, D-119, D-122: học tuần tự. Khóa bật sequential thì topic (unit) chỉ mở khi MỌI topic đứng trước đã xong
 * (không nhảy cóc). Unit đã từng mở thì giữ mở (D-259). Topic đầu và topic học thử luôn mở. Chỉ có chiều khóa thêm: gọi sau khi quyền truy cập thường (mua khóa,
 * học thử) đã cho phép. Mở sớm của giáo viên (FR-CLS-06) sẽ nối vào đây khi phân hệ lớp có.
 */
@Service
public class UnitUnlockService implements UnitLocks {

    public static final String UNIT_LOCKED = "unit_locked";

    private final UnitProgressRepository units;
    private final EarlyUnlocks early;
    private final UnitOpenings openings;
    private final ApplicationEventPublisher events;

    UnitUnlockService(UnitProgressRepository units, EarlyUnlocks early, UnitOpenings openings, ApplicationEventPublisher events) {
        this.units = units;
        this.early = early;
        this.openings = openings;
        this.events = events;
    }

    /** Vị trí học của học viên: index 0-based của unit đầu tiên chưa xong (= total nếu đã xong hết), topicId của unit đó. */
    public record Position(int index, int total, Long topicId) {}

    @Transactional(readOnly = true)
    public Position position(long userId, long courseId) {
        return positions(List.of(userId), courseId).get(userId);
    }

    /** Vị trí của nhiều học viên bằng hai truy vấn (thứ tự unit, unit chưa xong), không phụ thuộc số học viên. */
    @Transactional(readOnly = true)
    public Map<Long, Position> positions(Collection<Long> userIds, long courseId) {
        List<Long> ordered = units.orderedTopicIds(courseId);
        Map<Long, Set<Long>> unfinished = new HashMap<>();
        units.unfinishedTopicIdsOf(courseId, userIds).forEach(r -> unfinished.computeIfAbsent(((Number) r[0]).longValue(), k -> new HashSet<>())
                .add(((Number) r[1]).longValue()));
        Map<Long, Position> out = new HashMap<>();
        for (Long userId : userIds) {
            Set<Long> open = unfinished.getOrDefault(userId, Set.of());
            Position pos = new Position(ordered.size(), ordered.size(), null);
            for (int i = 0; i < ordered.size(); i++) {
                if (open.contains(ordered.get(i))) {
                    pos = new Position(i, ordered.size(), ordered.get(i));
                    break;
                }
            }
            out.put(userId, pos);
        }
        return out;
    }

    /** Topic CHƯA xong của học viên trong khóa (D-122). */
    @Transactional(readOnly = true)
    public Set<Long> unfinishedTopicIds(long userId, long courseId) {
        return new HashSet<>(units.unfinishedTopicIds(courseId, userId));
    }

    /** Topic bị khóa của khóa này đối với học viên; rỗng nếu khóa không bật tuần tự. */
    @Override
    @Transactional(readOnly = true)
    public Set<Long> lockedTopicIds(long userId, long courseId, boolean sequential) {
        if (!sequential) {
            return Set.of();
        }
        List<Long> ordered = units.orderedTopicIds(courseId);
        Set<Long> unfinished = new HashSet<>(units.unfinishedTopicIds(courseId, userId));
        Set<Long> kept = openings.openedTopics(userId, courseId);
        Set<Long> locked = new HashSet<>();
        List<Long> justOpened = new ArrayList<>();
        boolean blocked = false;
        for (int i = 0; i < ordered.size(); i++) {
            Long id = ordered.get(i);
            if (blocked) {
                locked.add(id);
            } else if (i > 0 && !kept.contains(id)) {
                justOpened.add(id); // unit đầu luôn mở, không cần ghi
            }
            blocked |= unfinished.contains(id);
        }
        keepOpen(userId, justOpened);
        locked.removeAll(kept); // D-259
        locked.removeAll(early.openedTopics(userId, courseId)); // giáo viên mở sớm (FR-CLS-06)
        return locked;
    }

    /** Topic đứng trước đầu tiên chưa xong và đang chặn topicId; rỗng nếu topicId mở. Khách (userId null) không bị chặn. */
    @Transactional(readOnly = true)
    public Optional<Long> blockingTopic(Long userId, Long topicId) {
        if (userId == null || topicId == null) {
            return Optional.empty();
        }
        var rows = units.courseOf(topicId);
        if (rows.isEmpty()) {
            return Optional.empty();
        }
        Object[] r = rows.get(0);
        boolean sequential = Boolean.TRUE.equals(r[1]);
        boolean freeTrial = Boolean.TRUE.equals(r[2]);
        if (!sequential || freeTrial) {
            return Optional.empty();
        }
        long courseId = ((Number) r[0]).longValue();
        if (early.openedTopics(userId, courseId).contains(topicId) || openings.openedTopics(userId, courseId).contains(topicId)) {
            return Optional.empty();
        }
        Set<Long> unfinished = new HashSet<>(units.unfinishedTopicIds(courseId, userId));
        List<Long> ordered = units.orderedTopicIds(courseId);
        for (Long id : ordered) {
            if (id.equals(topicId)) {
                if (!id.equals(ordered.getFirst())) {
                    keepOpen(userId, List.of(id));
                }
                return Optional.empty();
            }
            if (unfinished.contains(id)) {
                return Optional.of(id);
            }
        }
        return Optional.empty();
    }

    private void keepOpen(long userId, List<Long> topicIds) {
        if (!topicIds.isEmpty()) {
            events.publishEvent(new UnitOpenings.UnitsOpened(userId, topicIds));
        }
    }

    /** 403 unit_locked kèm topic cần hoàn thành trước. */
    public void requireUnlocked(Long userId, Long topicId) {
        blockingTopic(userId, topicId).ifPresent(blocker -> {
            // courseId, topicId để web dẫn tới màn điều kiện mở unit
            long courseId = ((Number) units.courseOf(topicId).get(0)[0]).longValue();
            throw ApiException.of(HttpStatus.FORBIDDEN, UNIT_LOCKED)
                    .details(Map.of("blockingTopicId", blocker, "courseId", courseId, "topicId", topicId));
        });
    }
}
