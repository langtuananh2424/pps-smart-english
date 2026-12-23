package com.pps.smartenglish.commerce.api;

import java.time.Instant;
import java.util.List;

public interface EnrollmentReader {

    /** Khóa đã xuất bản mà người dùng có enrollment, kể cả hết hạn; theo id khóa. */
    List<EnrolledCourse> myCourses(long userId);

    /** Khóa còn hạn sẽ hết trong (now, until], gần hạn nhất trước. */
    List<EnrolledCourse> expiring(long userId, Instant now, Instant until);
}
