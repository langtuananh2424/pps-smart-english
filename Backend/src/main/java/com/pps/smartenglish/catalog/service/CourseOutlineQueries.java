package com.pps.smartenglish.catalog.service;

import com.pps.smartenglish.catalog.api.CourseOutlineReader;
import com.pps.smartenglish.catalog.domain.CourseLevel;
import com.pps.smartenglish.catalog.repository.CourseLevelRepository;
import com.pps.smartenglish.catalog.repository.CourseRepository;
import com.pps.smartenglish.catalog.repository.LessonRepository;
import com.pps.smartenglish.catalog.repository.TopicRepository;
import com.pps.smartenglish.catalog.repository.TopicSectionRepository;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

@Component
class CourseOutlineQueries implements CourseOutlineReader {

    private static final String PUBLISHED = "PUBLISHED";

    private final CourseRepository courses;
    private final CourseLevelRepository levels;
    private final TopicRepository topics;
    private final LessonRepository lessons;
    private final TopicSectionRepository sections;

    CourseOutlineQueries(CourseRepository courses, CourseLevelRepository levels, TopicRepository topics,
                         LessonRepository lessons, TopicSectionRepository sections) {
        this.courses = courses;
        this.levels = levels;
        this.topics = topics;
        this.lessons = lessons;
        this.sections = sections;
    }

    @Override
    public Map<Long, CourseSummary> summaries(Collection<Long> courseIds) {
        return courses.findAllById(courseIds).stream().collect(Collectors.toMap(
                c -> c.getId(), c -> new CourseSummary(c.getId(), c.getSlug(), c.getTitle(), c.getStatus(), c.getDeliveryMode())));
    }

    @Override
    public boolean lockPublished(long courseId) {
        return courses.lockById(courseId).filter(c -> PUBLISHED.equals(c.getStatus())).isPresent();
    }

    @Override
    public Optional<CourseHead> published(long courseId) {
        return courses.findById(courseId).filter(c -> PUBLISHED.equals(c.getStatus()))
                .map(c -> new CourseHead(c.getId(), c.isSequential()));
    }

    @Override
    public Outline outline(long courseId) {
        var lvls = levels.findByCourseIdAndStatusOrderBySortOrderAscIdAsc(courseId, PUBLISHED);
        var tps = lvls.isEmpty() ? List.<com.pps.smartenglish.catalog.domain.Topic>of() : topics.findByLevelIdInAndStatusOrderBySortOrderAscIdAsc(
                lvls.stream().map(CourseLevel::getId).toList(), PUBLISHED);
        var topicIds = tps.stream().map(com.pps.smartenglish.catalog.domain.Topic::getId).toList();
        var lss = tps.isEmpty() ? List.<Lesson>of()
                : lessons.findByTopicIdInAndStatusOrderBySortOrderAscIdAsc(topicIds, PUBLISHED).stream()
                        .map(l -> new Lesson(l.getId(), l.getTopicId(), l.getSectionId(), l.getSortOrder(), l.getTitle(),
                                l.getType(), l.isSteps() ? null : l.getDurationSec(), l.isSteps())).toList();
        var parts = tps.isEmpty() ? List.<Section>of()
                : sections.findByTopicIdInOrderBySortOrderAscIdAsc(topicIds).stream()
                        .map(s -> new Section(s.getId(), s.getTopicId(), s.getTitle(), s.getSkill())).toList();
        return new Outline(lvls.stream().map(l -> new Level(l.getId(), l.getCode(), l.getTitle())).toList(),
                tps.stream().map(t -> new Topic(t.getId(), t.getLevelId(), t.getTitle(), t.isFreeTrial(),
                        t.getSkill())).toList(), lss, parts);
    }

    @Override
    public Map<Long, Long> visibleLessonCounts(Collection<Long> courseIds) {
        return lessons.countVisibleByCourse(courseIds).stream()
                .collect(Collectors.toMap(r -> (Long) r[0], r -> (Long) r[1]));
    }
}
