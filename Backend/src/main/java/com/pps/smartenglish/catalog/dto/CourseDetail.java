package com.pps.smartenglish.catalog.dto;

import com.pps.smartenglish.catalog.domain.TopicSkill;
import com.pps.smartenglish.catalog.dto.SectionDtos.SectionNode;
import java.math.BigDecimal;
import java.util.List;

public record CourseDetail(String slug, String title, String description, String targetType, BigDecimal bandFrom,
                           BigDecimal bandTo, int trialLessonCount, Long priceFromVnd, int levelCount, int lessonCount,
                           List<ProductOption> products, List<LevelNode> levels, Long courseId,
                           String deliveryMode, boolean sequential, int lessonCompletePercent, String thumbnailUrl) {

    public record LevelNode(Long id, String code, String title, List<TopicNode> topics) {}

    /** sections (FR-LMS-06): chỉ mục LESSON; rỗng khi topic không chia phần. */
    public record TopicNode(Long id, String title, boolean isFreeTrial, TopicSkill skill, List<LessonNode> lessons,
                            List<SectionNode> sections) {}

    public record LessonNode(Long id, String title, String type, Integer durationSec, boolean steps) {}
}
