package com.pps.smartenglish.placement.service;

import com.pps.smartenglish.placement.domain.PlacementAttempt;
import com.pps.smartenglish.placement.domain.PlacementManualGrade;
import com.pps.smartenglish.placement.dto.PlacementDtos.AttemptState;
import com.pps.smartenglish.placement.dto.PlacementLiveDtos.SessionOption;
import com.pps.smartenglish.placement.repository.PlacementAttemptRepository;
import com.pps.smartenglish.placement.repository.PlacementManualGradeRepository;
import com.pps.smartenglish.placement.repository.PlacementSessionRepository;
import com.pps.smartenglish.shared.error.ApiException;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Người làm bài xem, chọn ca thi Nói hoặc xin thi ngay. Thứ tự khóa: lượt rồi ca. */
@Service
public class PlacementSessionService {

    private static final int MAX = 50;

    private final PlacementSessionRepository sessions;
    private final PlacementAttemptRepository attempts;
    private final PlacementManualGradeRepository grades;
    private final PlacementAccess access;
    private final PlacementStates states;
    private final Clock clock;

    PlacementSessionService(PlacementSessionRepository sessions, PlacementAttemptRepository attempts, PlacementManualGradeRepository grades,
                            PlacementAccess access, PlacementStates states, Clock clock) {
        this.sessions = sessions;
        this.attempts = attempts;
        this.grades = grades;
        this.access = access;
        this.states = states;
        this.clock = clock;
    }

    @Transactional
    public List<SessionOption> available(long attemptId, Long userId, String token) {
        var a = access.lock(attemptId, userId, token);
        if (!a.hasSpeaking() || a.getWritingSubmittedAt() == null) {
            return List.of();
        }
        Instant now = Instant.now(clock);
        // đã vắng ở ca đang giữ thì phải chọn ca khác
        Long absentFrom = a.getSpeakingAbsentAt() == null ? null : a.getSessionId();
        var open = sessions.findAvailable(now, PageRequest.of(0, MAX)).stream().filter(s -> !s.getId().equals(absentFrom)).toList();
        Map<Long, Long> booked = open.isEmpty() ? Map.of()
                : attempts.countBySessionIds(open.stream().map(s -> s.getId()).toList()).stream()
                        .collect(Collectors.toMap(r -> (Long) r[0], r -> (Long) r[1]));
        return open.stream().map(s -> new SessionOption(s.getId(), s.getStartsAt(), s.getEntryUntil(),
                s.getCapacity() - booked.getOrDefault(s.getId(), 0L))).toList();
    }

    /** Chọn lại đúng ca đang giữ chỉ bỏ yêu cầu thi ngay và dấu hẹn lại. */
    @Transactional
    public AttemptState choose(long attemptId, Long userId, String token, long sessionId) {
        var a = access.lock(attemptId, userId, token);
        Instant now = Instant.now(clock);
        if (!canArrange(a, now) && !states.speakingPending(a)) {
            throw locked();
        }
        boolean same = Objects.equals(a.getSessionId(), sessionId);
        var session = sessions.lockById(sessionId).filter(s -> s.selectable(now) && !(same && a.getSpeakingAbsentAt() != null))
                .orElseThrow(() -> ApiException.of(HttpStatus.CONFLICT, "placement_session_unavailable"));
        if (!same && attempts.countBySessionId(sessionId) >= session.getCapacity()) {
            throw ApiException.of(HttpStatus.CONFLICT, "placement_session_full");
        }
        a.chooseSession(sessionId);
        attempts.save(a);
        freeGrader(a);
        return states.of(a, now);
    }

    /** Xin thi Nói ngay; đang chờ duyệt mà gọi lại thì giữ giờ xin cũ. Ca chưa tới giờ vẫn giữ chỗ tới khi được mời. */
    @Transactional
    public AttemptState requestSpeaking(long attemptId, Long userId, String token) {
        var a = access.lock(attemptId, userId, token);
        Instant now = Instant.now(clock);
        if (states.speakingPending(a)) {
            return states.of(a, now);
        }
        if (!canArrange(a, now)) {
            throw locked();
        }
        boolean keepsSeat = a.getSessionId() != null && sessions.findById(a.getSessionId())
                .filter(s -> !s.cancelled() && now.isBefore(s.getStartsAt())).isPresent();
        if (!keepsSeat) {
            a.releaseSession();
        }
        a.requestSpeaking(now);
        attempts.save(a);
        freeGrader(a);
        return states.of(a, now);
    }

    @Transactional
    public AttemptState withdrawSpeaking(long attemptId, Long userId, String token) {
        var a = access.lock(attemptId, userId, token);
        if (a.getSpeakingInvitedAt() != null) {
            throw locked();
        }
        if (states.speakingPending(a)) {
            a.withdrawSpeakingRequest();
            attempts.save(a);
            freeGrader(a);
        }
        return states.of(a, Instant.now(clock));
    }

    /** Chặng còn được chọn ca hoặc xin thi ngay; cả hai chỉ có sau khi nộp Viết. */
    private boolean canArrange(PlacementAttempt a, Instant now) {
        var stage = states.at(a, now).stage();
        return stage == PlacementStage.CHOOSE_SESSION || stage == PlacementStage.WAITING;
    }

    /** Khách đổi cách thi thì người nhận chấm trước đó không giữ lượt Nói nữa, để giáo viên khác nhận được. */
    private void freeGrader(PlacementAttempt a) {
        grades.findByAttemptIdAndSkill(a.getId(), PlacementManualGrade.SPEAKING)
                .filter(g -> g.getBand() == null && g.getGraderId() != null).ifPresent(g -> {
                    g.release();
                    grades.save(g);
                });
    }

    private static ApiException locked() {
        return ApiException.of(HttpStatus.CONFLICT, "placement_session_locked");
    }
}
