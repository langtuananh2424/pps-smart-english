package com.pps.smartenglish.placement.service;

import com.pps.smartenglish.placement.dto.PlacementDtos.AttemptState;
import com.pps.smartenglish.placement.dto.PlacementLiveDtos.SessionOption;
import com.pps.smartenglish.placement.repository.PlacementAttemptRepository;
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

/** Người làm bài xem và chọn ca. Thứ tự khóa: lượt rồi ca. */
@Service
public class PlacementSessionService {

    private static final int MAX = 50;

    private final PlacementSessionRepository sessions;
    private final PlacementAttemptRepository attempts;
    private final PlacementAccess access;
    private final PlacementStates states;
    private final Clock clock;

    PlacementSessionService(PlacementSessionRepository sessions, PlacementAttemptRepository attempts, PlacementAccess access,
                            PlacementStates states, Clock clock) {
        this.sessions = sessions;
        this.attempts = attempts;
        this.access = access;
        this.states = states;
        this.clock = clock;
    }

    @Transactional
    public List<SessionOption> available(long attemptId, Long userId, String token) {
        var a = access.lock(attemptId, userId, token);
        if (!a.hasWriting()) {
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

    @Transactional
    public AttemptState choose(long attemptId, Long userId, String token, long sessionId) {
        var a = access.lock(attemptId, userId, token);
        Instant now = Instant.now(clock);
        var stage = states.at(a, now).stage();
        if (stage != PlacementStage.CHOOSE_SESSION && stage != PlacementStage.WAITING) {
            throw ApiException.of(HttpStatus.CONFLICT, "placement_session_locked");
        }
        boolean retake = a.getWritingSubmittedAt() != null;
        boolean same = Objects.equals(a.getSessionId(), sessionId);
        var session = sessions.lockById(sessionId).filter(s -> s.selectable(now) && !(same && a.getSpeakingAbsentAt() != null))
                .orElseThrow(() -> ApiException.of(HttpStatus.CONFLICT, "placement_session_unavailable"));
        if (!same) {
            if (attempts.countBySessionId(sessionId) >= session.getCapacity()) {
                throw ApiException.of(HttpStatus.CONFLICT, "placement_session_full");
            }
            if (retake) {
                a.retakeSpeaking(sessionId);
            } else {
                a.chooseSession(sessionId);
            }
            attempts.save(a);
        }
        return states.of(a, now);
    }
}
