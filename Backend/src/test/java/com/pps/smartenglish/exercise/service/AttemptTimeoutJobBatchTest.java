package com.pps.smartenglish.exercise.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pps.smartenglish.exercise.config.LearningStatsProperties;
import com.pps.smartenglish.exercise.domain.StudentAttempt;
import com.pps.smartenglish.exercise.repository.StudentAttemptRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Pageable;

/** Lượt quá hạn được đọc theo lô; lô đầu toàn lượt lỗi vẫn không chặn lô sau. */
class AttemptTimeoutJobBatchTest {

    private static StudentAttempt attempt(long id) {
        var a = mock(StudentAttempt.class);
        when(a.getId()).thenReturn(id);
        when(a.getUserId()).thenReturn(1L);
        when(a.expired(any())).thenReturn(true);
        return a;
    }

    @Test
    void walksBatchesByIdPastFailingRows() {
        var repo = mock(StudentAttemptRepository.class);
        var submissions = mock(SubmissionService.class);
        var first = List.of(attempt(1), attempt(2));
        var second = List.of(attempt(3));
        when(repo.findRunningTimed(0L, Pageable.ofSize(2))).thenReturn(first);
        when(repo.findRunningTimed(2L, Pageable.ofSize(2))).thenReturn(second);
        when(submissions.submit(anyLong(), org.mockito.ArgumentMatchers.longThat(id -> id < 3), any()))
                .thenThrow(new IllegalStateException("boom"));
        var job = new AttemptTimeoutJob(repo, submissions, Clock.fixed(Instant.EPOCH, ZoneOffset.UTC),
                mock(LearningStatsProperties.class), false, 2);

        assertEquals(1, job.tick());
        verify(submissions).submit(1L, 3L, null);
    }
}
