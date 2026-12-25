package com.pps.smartenglish.placement.service;

import com.pps.smartenglish.placement.domain.PlacementSession;
import com.pps.smartenglish.placement.dto.AdminPlacementLiveDtos.SessionInput;
import com.pps.smartenglish.placement.dto.AdminPlacementLiveDtos.SessionRow;
import com.pps.smartenglish.placement.repository.PlacementAttemptRepository;
import com.pps.smartenglish.placement.repository.PlacementSessionRepository;
import com.pps.smartenglish.shared.audit.AuditRecorder;
import com.pps.smartenglish.shared.error.ApiException;
import com.pps.smartenglish.shared.web.CursorPage;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Quản trị ca thi (15.4). Mọi thay đổi khóa dòng ca, cùng khóa với lúc người làm bài chọn chỗ. */
@Service
public class AdminPlacementSessionService {

    private static final int MAX_CAPACITY = 500;

    private final PlacementSessionRepository sessions;
    private final PlacementAttemptRepository attempts;
    private final AuditRecorder audit;
    private final Clock clock;
    private final int defaultCapacity;

    AdminPlacementSessionService(PlacementSessionRepository sessions, PlacementAttemptRepository attempts, AuditRecorder audit,
                                 Clock clock, @Value("${app.placement.session-capacity:10}") int defaultCapacity) {
        this.sessions = sessions;
        this.attempts = attempts;
        this.audit = audit;
        this.clock = clock;
        this.defaultCapacity = defaultCapacity;
    }

    /** UPCOMING: còn trong hạn vào, sớm trước; PAST: đã hết hạn vào, mới trước. */
    @Transactional(readOnly = true)
    public CursorPage<SessionRow> list(String scope, String page, String limit) {
        boolean past = "PAST".equals(scope);
        if (!past && scope != null && !scope.isBlank() && !"UPCOMING".equals(scope)) {
            throw ApiException.invalid("scope", "placement_scope_invalid");
        }
        var at = AdminPages.of(page, limit);
        var pageable = PageRequest.of(at.index(), at.size());
        Instant now = Instant.now(clock);
        var found = past ? sessions.findByEntryUntilLessThanOrderByStartsAtDescIdDesc(now, pageable)
                : sessions.findByEntryUntilGreaterThanEqualOrderByStartsAtAscIdAsc(now, pageable);
        var ids = found.getContent().stream().map(PlacementSession::getId).toList();
        Map<Long, Long> booked = ids.isEmpty() ? Map.of() : attempts.countBySessionIds(ids).stream()
                .collect(Collectors.toMap(r -> (Long) r[0], r -> (Long) r[1]));
        List<SessionRow> rows = found.getContent().stream().map(s -> row(s, booked.getOrDefault(s.getId(), 0L))).toList();
        return new CursorPage<>(rows, null, found.getTotalElements());
    }

    @Transactional
    public SessionRow create(long adminId, SessionInput req) {
        requireTimes(req);
        int capacity = capacity(req.capacity(), defaultCapacity);
        var session = sessions.save(new PlacementSession(req.startsAt(), req.entryUntil(), capacity, adminId));
        var after = row(session, 0);
        audit.record("CREATE", "PLACEMENT_SESSION", session.getId(), null, after);
        return after;
    }

    @Transactional
    public SessionRow update(long id, SessionInput req) {
        var session = lock(id);
        if (session.cancelled()) {
            throw ApiException.of(HttpStatus.CONFLICT, "placement_session_unavailable").message("placement_session_cancelled");
        }
        requireTimes(req);
        int capacity = capacity(req.capacity(), session.getCapacity());
        long booked = attempts.countBySessionId(id);
        if (capacity < booked) {
            throw ApiException.of(HttpStatus.CONFLICT, "placement_session_capacity").field("capacity", "placement_session_capacity");
        }
        var before = row(session, booked);
        session.reschedule(req.startsAt(), req.entryUntil(), capacity);
        sessions.save(session);
        var after = row(session, booked);
        audit.record("UPDATE", "PLACEMENT_SESSION", id, before, after);
        return after;
    }

    /** Gọi lại không đổi gì. Người đang viết vẫn làm hết, người khác được yêu cầu chọn ca mới. */
    @Transactional
    public SessionRow cancel(long id) {
        var session = lock(id);
        long booked = attempts.countBySessionId(id);
        if (!session.cancelled()) {
            var before = row(session, booked);
            session.cancel();
            sessions.save(session);
            audit.record("CANCEL", "PLACEMENT_SESSION", id, before, row(session, booked));
        }
        return row(session, booked);
    }

    /** Gỡ chỗ của một lượt chưa bắt đầu Viết. Thứ tự khóa: lượt rồi ca. */
    @Transactional
    public void removeAttempt(long sessionId, long attemptId) {
        var a = attempts.lockById(attemptId).orElseThrow(PlacementAccess::notFound);
        lock(sessionId);
        if (a.getSessionId() == null || a.getSessionId() != sessionId) {
            throw PlacementAccess.notFound();
        }
        if (a.getWritingStartedAt() != null) {
            throw ApiException.of(HttpStatus.CONFLICT, "placement_session_locked");
        }
        a.chooseSession(null);
        attempts.save(a);
        audit.record("PLACEMENT_SEAT_REMOVE", "PLACEMENT_ATTEMPT", attemptId, Map.of("sessionId", sessionId), null);
    }

    private PlacementSession lock(long id) {
        return sessions.lockById(id).orElseThrow(() -> ApiException.of(HttpStatus.NOT_FOUND, "placement_session_not_found"));
    }

    private void requireTimes(SessionInput req) {
        if (!req.entryUntil().isAfter(req.startsAt()) || !req.entryUntil().isAfter(Instant.now(clock))) {
            throw ApiException.invalid("entryUntil", "placement_session_time");
        }
        AdminDates.requireNear("entryUntil", req.entryUntil(), Instant.now(clock));
        AdminDates.requireNear("startsAt", req.startsAt(), Instant.now(clock));
    }

    private static int capacity(Integer requested, int fallback) {
        int capacity = requested == null ? fallback : requested;
        if (capacity < 1 || capacity > MAX_CAPACITY) {
            throw ApiException.invalid("capacity", "placement_session_capacity_range");
        }
        return capacity;
    }

    private static SessionRow row(PlacementSession s, long booked) {
        return new SessionRow(s.getId(), s.getStartsAt(), s.getEntryUntil(), s.getCapacity(), booked, s.getStatus());
    }
}
