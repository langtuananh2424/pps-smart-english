package com.pps.smartenglish.catalog.domain;

import com.pps.smartenglish.catalog.api.SectionLayout;
import com.pps.smartenglish.shared.domain.Auditable;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** FR-LMS-06: một phần học của topic; mục (bài giảng, bộ bài tập) trỏ về qua section_id. */
@Entity
@Table(name = "topic_sections")
public class TopicSection extends Auditable implements SectionLayout.Part {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "topic_id", updatable = false)
    private Long topicId;

    private String title;

    @Enumerated(EnumType.STRING)
    private PracticeSkill skill;

    @Column(name = "sort_order")
    private int sortOrder;

    protected TopicSection() {}

    public TopicSection(Long topicId, String title, PracticeSkill skill, int sortOrder) {
        this.topicId = topicId;
        update(title, skill, sortOrder);
    }

    public void update(String title, PracticeSkill skill, int sortOrder) {
        this.title = title;
        this.skill = skill;
        this.sortOrder = sortOrder;
    }

    public Long getId() { return id; }
    public Long getTopicId() { return topicId; }
    public String getTitle() { return title; }
    public PracticeSkill getSkill() { return skill; }
    public int getSortOrder() { return sortOrder; }
}
