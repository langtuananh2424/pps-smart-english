package com.pps.smartenglish.placement.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;

/** Điểm giáo viên chấm cho một kỹ năng của một lượt. Mọi thay đổi chạy dưới khóa dòng lượt. */
@Entity
@Table(name = "placement_manual_grades")
public class PlacementManualGrade {

    public static final String WRITING = "WRITING";
    public static final String SPEAKING = "SPEAKING";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "attempt_id", nullable = false, updatable = false)
    private Long attemptId;

    @Column(nullable = false, updatable = false, length = 20)
    private String skill;

    /** Người đang giữ bài. */
    @Column(name = "grader_id")
    private Long graderId;

    @Column(name = "claimed_at")
    private Instant claimedAt;

    private BigDecimal band;

    private String comment;

    @Column(name = "graded_by")
    private Long gradedBy;

    @Column(name = "graded_at")
    private Instant gradedAt;

    protected PlacementManualGrade() {}

    public PlacementManualGrade(Long attemptId, String skill) {
        this.attemptId = attemptId;
        this.skill = skill;
    }

    public Long getAttemptId() { return attemptId; }
    public String getSkill() { return skill; }
    public Long getGraderId() { return graderId; }
    public BigDecimal getBand() { return band; }
    public String getComment() { return comment; }
    public Instant getGradedAt() { return gradedAt; }

    public void claim(Long userId, Instant now) {
        this.graderId = userId;
        this.claimedAt = now;
    }

    public void release() {
        this.graderId = null;
        this.claimedAt = null;
    }

    public void grade(BigDecimal band, String comment, Long userId, Instant now) {
        this.band = band;
        this.comment = comment;
        this.gradedBy = userId;
        this.gradedAt = now;
    }
}
