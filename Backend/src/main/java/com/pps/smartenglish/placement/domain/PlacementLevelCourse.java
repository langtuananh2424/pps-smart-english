package com.pps.smartenglish.placement.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "placement_level_courses")
public class PlacementLevelCourse {
    @Id
    @Enumerated(EnumType.STRING)
    @Column(length = 8)
    private CefrLevel level;

    @Column(name = "course_id", nullable = false)
    private Long courseId;

    protected PlacementLevelCourse() {}

    public PlacementLevelCourse(CefrLevel level, Long courseId) {
        this.level = level;
        this.courseId = courseId;
    }

    public CefrLevel getLevel() { return level; }
    public Long getCourseId() { return courseId; }
}
