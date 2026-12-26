package com.pps.smartenglish.lms.api;

import java.util.Set;

public interface UnitLocks {

    /** Topic bị khóa của khóa này đối với học viên; rỗng nếu khóa không bật tuần tự. */
    Set<Long> lockedTopicIds(long userId, long courseId, boolean sequential);
}
