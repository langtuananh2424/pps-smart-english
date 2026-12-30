package com.pps.smartenglish.placement.service;

import com.pps.smartenglish.placement.domain.CefrLevel;
import com.pps.smartenglish.placement.domain.PlacementAttempt;
import com.pps.smartenglish.placement.dto.AdminPlacementLiveDtos.GradeInput;
import com.pps.smartenglish.placement.dto.PlacementDtos.CourseRef;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

interface PlacementScale {
    record Grade(BigDecimal band, CefrLevel level) {}
    record ManualScore(BigDecimal band, Integer percent, CefrLevel level) {}
    record Outcome(Map<String, Grade> skills, Grade overall) {}

    String kind();
    Outcome convert(long bankId, Map<String, BigDecimal> percents);
    /** Kết quả chung từ kết quả từng kỹ năng (tự chấm hoặc chấm tay). */
    Grade overall(Collection<Grade> skills);
    /** skills: mọi kỹ năng của đề, kể cả chấm tay; mỗi thang tự chọn phần phải có bảng. */
    void requirePublishable(long bankId, Set<String> skills);
    /** Kiểm điểm giáo viên nhập theo thang rồi quy đổi theo bảng hiện hành. */
    ManualScore manual(long bankId, String skill, GradeInput input);
    Optional<CourseRef> recommend(Grade overall);
    Map<Long, CourseRef> recommend(Collection<PlacementAttempt> attempts);
}
