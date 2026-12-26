package com.pps.smartenglish.placement.domain;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import org.hibernate.annotations.DynamicUpdate;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Một phần (kỹ năng) của lượt làm theo từng phần (D-263). Mọi thay đổi chạy dưới khóa dòng lượt. */
@Entity
@Table(name = "placement_steps")
@DynamicUpdate
public class PlacementStep {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "attempt_id", nullable = false, updatable = false)
    private Long attemptId;

    @Column(nullable = false, updatable = false, length = 20)
    private String skill;

    @Column(nullable = false)
    private int position;

    /** Chụp lúc bắt đầu lượt; null với phần Nói. */
    @Column(name = "time_limit_sec", updatable = false)
    private Integer timeLimitSec;

    /** Phần Nói: lúc tới lượt gần nhất. */
    @Column(name = "started_at")
    private Instant startedAt;

    @Column(name = "deadline_at")
    private Instant deadlineAt;

    @JdbcTypeCode(SqlTypes.JSON)
    private JsonNode draft;

    @JdbcTypeCode(SqlTypes.JSON)
    private JsonNode answers;

    @Column(name = "finished_at")
    private Instant finishedAt;

    protected PlacementStep() {}

    public PlacementStep(Long attemptId, String skill, int position, Integer timeLimitSec) {
        this.attemptId = attemptId;
        this.skill = skill;
        this.position = position;
        this.timeLimitSec = timeLimitSec;
    }

    public Long getAttemptId() { return attemptId; }
    public String getSkill() { return skill; }
    public int getPosition() { return position; }
    public Integer getTimeLimitSec() { return timeLimitSec; }
    public Instant getStartedAt() { return startedAt; }
    public Instant getDeadlineAt() { return deadlineAt; }
    public JsonNode getDraft() { return draft; }
    public JsonNode getAnswers() { return answers; }
    public Instant getFinishedAt() { return finishedAt; }

    public boolean finished() {
        return finishedAt != null;
    }

    /** Phần không có giờ (Nói) thì không có hạn. */
    public void start(Instant now) {
        this.startedAt = now;
        this.deadlineAt = timeLimitSec == null ? null : now.plusSeconds(timeLimitSec);
    }

    public void saveDraft(JsonNode answers) {
        this.draft = answers;
    }

    public void finish(Instant now, JsonNode answers) {
        this.finishedAt = now;
        this.answers = answers;
    }

    /** Hoãn xuống cuối; tới lượt lại thì tính giờ tới lượt mới. */
    public void defer(int newPosition) {
        this.position = newPosition;
        this.startedAt = null;
    }
}
