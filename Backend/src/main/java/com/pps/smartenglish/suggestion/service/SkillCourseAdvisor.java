package com.pps.smartenglish.suggestion.service;

import com.pps.smartenglish.catalog.domain.Course;
import com.pps.smartenglish.exercise.domain.PracticeSkill;
import com.pps.smartenglish.placement.service.CourseRecommender;
import com.pps.smartenglish.profile.dto.QaDtos.Skill;
import com.pps.smartenglish.suggestion.config.SuggestionProperties;
import com.pps.smartenglish.suggestion.dto.SuggestionDtos.SkillNeed;
import com.pps.smartenglish.suggestion.dto.SuggestionDtos.SkillReason;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * FR-GOAL-03, D-229 (mặc định D-247): chọn khóa gợi ý thêm cho kỹ năng yếu.
 * <ol>
 *   <li>Kỹ năng kiểm tra đầu vào đo được (Nghe, Đọc, Ngữ pháp) có band &lt;= band tổng - mức chênh cấu hình: khóa luyện
 *   kỹ năng đó chứa band kỹ năng; không có thì khóa toàn diện chứa band kỹ năng.</li>
 *   <li>Kỹ năng chọn ở Q&A mà kiểm tra đầu vào không đo (Viết, Nói; hoặc mọi kỹ năng khi chưa làm kiểm tra): khóa luyện
 *   kỹ năng đó chứa band tổng. Không có thì bỏ, vì khóa toàn diện chứa band tổng đã là khóa chính.</li>
 * </ol>
 * Khóa trùng khóa chính hoặc lộ trình thì bỏ; một khóa phủ nhiều kỹ năng thì gộp lý do.
 */
@Component
class SkillCourseAdvisor {

    record Advice(Course course, boolean comprehensive, List<SkillNeed> needs) {}

    private final SuggestionProperties props;

    SkillCourseAdvisor(SuggestionProperties props) {
        this.props = props;
    }

    /**
     * ranged: khóa đã xuất bản có dải band; taken: id khóa chính và lộ trình; measured: band từng kỹ năng của kiểm tra
     * đầu vào (mã LISTENING/READING/GRAMMAR), rỗng khi chưa làm.
     */
    List<Advice> advise(List<Course> ranged, Set<Long> taken, BigDecimal overall, Map<String, BigDecimal> measured,
                        Collection<Skill> wanted) {
        Map<Long, Advice> out = new LinkedHashMap<>();
        for (SkillNeed need : needs(overall, measured, wanted)) {
            Optional<Course> skillCourse = CourseRecommender.skillCourse(ranged, need.skill(), need.band());
            boolean comprehensive = skillCourse.isEmpty();
            Optional<Course> pick = skillCourse.or(() -> need.reason() == SkillReason.LOW_BAND
                    ? CourseRecommender.plan(ranged, need.band(), null).map(CourseRecommender.Plan::primary) : Optional.empty());
            pick.filter(c -> !taken.contains(c.getId())).ifPresent(c -> out.merge(c.getId(),
                    new Advice(c, comprehensive, List.of(need)),
                    (a, b) -> new Advice(a.course(), a.comprehensive(), concat(a.needs(), b.needs()))));
        }
        return List.copyOf(out.values());
    }

    /** Kỹ năng đo được thấp nhất đứng trước; sau đó kỹ năng chọn ở Q&A theo thứ tự học viên chọn. */
    List<SkillNeed> needs(BigDecimal overall, Map<String, BigDecimal> measured, Collection<Skill> wanted) {
        List<SkillNeed> needs = new ArrayList<>();
        if (overall == null) {
            return needs;
        }
        BigDecimal threshold = overall.subtract(props.weakSkillGap());
        measured.entrySet().stream()
                .filter(e -> e.getValue().compareTo(threshold) <= 0)
                .sorted(Map.Entry.<String, BigDecimal>comparingByValue().thenComparing(Map.Entry.comparingByKey()))
                .forEach(e -> skill(e.getKey()).ifPresent(s -> needs.add(new SkillNeed(s, SkillReason.LOW_BAND, e.getValue()))));
        for (Skill w : wanted) {
            // Kỹ năng kiểm tra đầu vào đã đo thì theo kết quả đo, không theo câu trả lời Q&A (D-247).
            if (!measured.containsKey(w.name())) {
                needs.add(new SkillNeed(PracticeSkill.valueOf(w.name()), SkillReason.WANTS_TO_IMPROVE, overall));
            }
        }
        return needs;
    }

    private static Optional<PracticeSkill> skill(String code) {
        try {
            return Optional.of(PracticeSkill.valueOf(code));
        } catch (IllegalArgumentException e) {
            return Optional.empty(); // mã lạ trong dữ liệu cũ thì bỏ qua
        }
    }

    private static List<SkillNeed> concat(List<SkillNeed> a, List<SkillNeed> b) {
        List<SkillNeed> all = new ArrayList<>(a);
        all.addAll(b);
        return List.copyOf(all);
    }
}
