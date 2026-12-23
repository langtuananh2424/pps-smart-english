package com.pps.smartenglish.exercise.api;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public interface AttemptReader {

    record OpenAttempt(Long attemptId, Long bankId, String bankTitle, boolean extra, Long remainingSec) {}

    /** Lần nộp gần nhất theo bộ. */
    Map<Long, Instant> lastSubmitted(long userId, Collection<Long> bankIds);

    /** Lượt dở mới nhất còn hạn; lượt đã hết giờ chờ job tự nộp nên không trả. */
    Optional<OpenAttempt> openAttempt(long userId, Instant now);

    /** Lần làm bài gần nhất theo khóa. */
    Map<Long, Instant> lastActivityByCourse(long userId, Collection<Long> courseIds);

    /** D-62: câu đã nộp và câu đúng theo khóa, trong bộ PRACTICE của khóa, mọi lượt đã nộp. */
    List<TypeCount> answerCounts(long userId, Collection<Long> courseIds);
}
