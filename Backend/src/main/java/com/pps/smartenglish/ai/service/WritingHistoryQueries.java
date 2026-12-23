package com.pps.smartenglish.ai.service;

import com.pps.smartenglish.ai.api.WritingHistory;
import com.pps.smartenglish.ai.repository.WritingSessionRepository;
import java.time.Instant;
import java.util.Collection;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

@Component
class WritingHistoryQueries implements WritingHistory {

    private final WritingSessionRepository sessions;

    WritingHistoryQueries(WritingSessionRepository sessions) {
        this.sessions = sessions;
    }

    @Override
    public Map<Long, Instant> lastSubmitted(long userId, Collection<Long> questionIds) {
        return sessions.lastSubmitted(userId, questionIds).stream()
                .collect(Collectors.toMap(r -> (Long) r[0], r -> (Instant) r[1]));
    }
}
