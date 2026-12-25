package com.pps.smartenglish.catalog.api;

import com.pps.smartenglish.catalog.domain.PracticeSkill;
import com.pps.smartenglish.catalog.domain.TopicSkill;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Đọc cây khóa đã xuất bản cho module khác, không lộ entity của catalog. */
public interface CourseOutlineReader {

    record CourseHead(Long id, boolean sequential) {}

    record CourseSummary(Long id, String slug, String title, String status, String deliveryMode) {}

    Map<Long, CourseSummary> summaries(Collection<Long> courseIds);

    boolean lockPublished(long courseId);

    record Level(Long id, String code, String title) {}

    record Topic(Long id, Long levelId, String title, boolean freeTrial, TopicSkill skill) {}

    record Lesson(Long id, Long topicId, Long sectionId, int sortOrder, String title, String type, Integer durationSec, boolean steps)
            implements SectionLayout.Item {
        @Override public Long getId() { return id; }
        @Override public Long getSectionId() { return sectionId; }
        @Override public int getSortOrder() { return sortOrder; }
    }

    record Section(Long id, Long topicId, String title, PracticeSkill skill) implements SectionLayout.Part {
        @Override public Long getId() { return id; }
        @Override public String getTitle() { return title; }
        @Override public PracticeSkill getSkill() { return skill; }
    }

    record Outline(List<Level> levels, List<Topic> topics, List<Lesson> lessons, List<Section> sections) {}

    /** Rỗng khi không có khóa hoặc khóa chưa xuất bản. */
    Optional<CourseHead> published(long courseId);

    /** Chỉ level, topic, bài PUBLISHED; cha DRAFT thì con không có trong cây (cùng quy tắc CatalogService). */
    Outline outline(long courseId);

    /** Số bài học viên thấy được (bài, topic, level đều PUBLISHED) theo khóa. */
    Map<Long, Long> visibleLessonCounts(Collection<Long> courseIds);
}
