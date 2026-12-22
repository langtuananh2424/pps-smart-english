package com.pps.smartenglish.suggestion.dto;

import com.pps.smartenglish.exercise.domain.PracticeSkill;
import java.math.BigDecimal;
import java.util.List;

public final class SuggestionDtos {

    private SuggestionDtos() {}

    /** Nguồn của band hiện tại: kiểm tra đầu vào, trình độ tự đánh giá, hoặc chưa có gì. */
    public enum Basis { PLACEMENT, SELF_LEVEL, NONE }

    public record CourseCard(Long courseId, String slug, String title, BigDecimal bandFrom, BigDecimal bandTo,
                             int trialLessonCount, Long priceFromVnd) {}

    /** LOW_BAND: kiểm tra đầu vào đo được band thấp; WANTS_TO_IMPROVE: học viên chọn ở Q&A (FR-GOAL-01). */
    public enum SkillReason { LOW_BAND, WANTS_TO_IMPROVE }

    /** band: band của kỹ năng (LOW_BAND) hoặc band tổng dùng để chọn khóa (WANTS_TO_IMPROVE). */
    public record SkillNeed(PracticeSkill skill, SkillReason reason, BigDecimal band) {}

    /**
     * D-229: khóa gợi ý thêm cho kỹ năng yếu. comprehensive true khi không có khóa luyện kỹ năng phù hợp nên gợi khóa
     * toàn diện có dải band chứa band kỹ năng. needs: các lý do (một khóa có thể phủ nhiều kỹ năng).
     */
    public record SkillCourse(CourseCard course, boolean comprehensive, List<SkillNeed> needs) {}

    /**
     * primary null khi chưa biết band hoặc không khóa nào có dải band; path là các khóa kế tiếp tới band mục tiêu;
     * skillCourses rỗng khi không có kỹ năng yếu hoặc không còn khóa phù hợp (khác primary và path).
     */
    public record CourseSuggestion(Basis basis, BigDecimal currentBand, BigDecimal targetBand, CourseCard primary,
                                   List<CourseCard> path, List<SkillCourse> skillCourses) {

        public CourseSuggestion(Basis basis, BigDecimal currentBand, BigDecimal targetBand, CourseCard primary,
                                List<CourseCard> path) {
            this(basis, currentBand, targetBand, primary, path, List.of());
        }
    }
}
