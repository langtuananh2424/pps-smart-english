package com.pps.smartenglish.placement.service;

import com.pps.smartenglish.placement.domain.PlacementAttempt;
import com.pps.smartenglish.placement.domain.PlacementSession;
import com.pps.smartenglish.placement.dto.PlacementDtos.AttemptState;
import com.pps.smartenglish.placement.dto.PlacementLiveDtos.Live;
import com.pps.smartenglish.placement.dto.PlacementLiveDtos.SessionRef;
import com.pps.smartenglish.placement.repository.PlacementSessionRepository;
import java.time.Instant;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Trạng thái lượt trả cho người làm bài. Người gọi đã khóa lượt và kiểm quyền. */
@Component
class PlacementStates {

    private final PlacementSessionRepository sessions;
    private final PlacementResultService results;
    private final int refreshSec;

    PlacementStates(PlacementSessionRepository sessions, PlacementResultService results,
                    @Value("${app.placement.refresh-sec:10}") int refreshSec) {
        this.sessions = sessions;
        this.results = results;
        this.refreshSec = refreshSec;
    }

    AttemptState of(PlacementAttempt a, Instant now) {
        var live = a.hasWriting() ? live(a, now) : null;
        return a.submitted() ? new AttemptState("SUBMITTED", 0, results.of(a), live)
                : new AttemptState("IN_PROGRESS", PlacementSubmitService.remainingSec(a, now), null, live);
    }

    PlacementStage.At at(PlacementAttempt a, Instant now) {
        return PlacementStage.of(a, session(a), now);
    }

    private PlacementSession session(PlacementAttempt a) {
        return a.getSessionId() == null ? null : sessions.findById(a.getSessionId()).orElse(null);
    }

    private Live live(PlacementAttempt a, Instant now) {
        var session = session(a);
        var at = PlacementStage.of(a, session, now);
        return new Live(at.stage(), a.getExamCode(),
                session == null ? null : new SessionRef(session.getId(), session.getStartsAt(), session.getEntryUntil()),
                at.sessionIssue(), at.stage() == PlacementStage.WRITING ? PlacementWritingService.remainingSec(a, now) : null,
                a.getWritingTimeLimitSec(), now, refreshSec);
    }
}
