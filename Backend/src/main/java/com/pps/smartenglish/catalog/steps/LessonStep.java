package com.pps.smartenglish.catalog.steps;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "lesson_steps")
public class LessonStep {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(updatable = false)
    private Long lessonId;

    @Enumerated(EnumType.STRING)
    private StepType type;

    private int sortOrder;
    private long contentVersion;

    @JdbcTypeCode(SqlTypes.JSON)
    private StepContent content;

    protected LessonStep() {}

    LessonStep(long lessonId, StepType type, int sortOrder, long contentVersion, StepContent content) {
        this.lessonId = lessonId;
        this.type = type;
        this.sortOrder = sortOrder;
        this.contentVersion = contentVersion;
        this.content = content;
    }

    public Long getId() { return id; }
    public StepType getType() { return type; }
    public int getSortOrder() { return sortOrder; }
    public long getContentVersion() { return contentVersion; }
    public StepContent getContent() { return content; }

    void reorder(int sortOrder) { this.sortOrder = sortOrder; }

    void update(StepType type, StepContent content, long version) {
        if (this.type != type || !this.content.equals(content)) {
            this.type = type;
            this.content = content;
            this.contentVersion = version;
        }
    }
}
