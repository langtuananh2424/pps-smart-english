package com.pps.smartenglish.ai.api;

import java.time.Instant;
import java.util.Collection;
import java.util.Map;

public interface WritingHistory {

    /** Lần nộp bài viết gần nhất theo câu. */
    Map<Long, Instant> lastSubmitted(long userId, Collection<Long> questionIds);
}
