package com.pps.smartenglish.catalog.dto;

import com.pps.smartenglish.catalog.dto.CategoryDtos.CategoryRef;
import com.pps.smartenglish.exercise.domain.PracticeSkill;
import java.math.BigDecimal;
import java.util.List;

/**
 * Thẻ khóa học công khai (D-54). priceFromVnd null khi chưa có gói bán; trialLessonCount 0 khi không có topic học thử.
 * category null khi khóa chưa gán danh mục (D-228); skills rỗng = khóa toàn diện (D-247).
 */
public record CourseSummary(String slug, String title, String description, String targetType, BigDecimal bandFrom,
                            BigDecimal bandTo, int trialLessonCount, Long priceFromVnd, int levelCount, int lessonCount,
                            String thumbnailUrl, CategoryRef category, List<PracticeSkill> skills) {}
