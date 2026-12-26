package com.pps.smartenglish.commerce.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** FR-COM-08: khóa courseId đang được mở kèm từ khóa chính mainCourseId. */
@Entity
@Table(name = "enrollment_bonus_grants")
public class BonusGrant {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false, updatable = false)
    private Long userId;

    @Column(name = "course_id", nullable = false, updatable = false)
    private Long courseId;

    @Column(name = "main_course_id", nullable = false, updatable = false)
    private Long mainCourseId;

    /** null = không giới hạn. */
    @Column(name = "expires_at")
    private Instant expiresAt;

    protected BonusGrant() {}

    public BonusGrant(Long userId, Long courseId, Long mainCourseId, Instant expiresAt) {
        this.userId = userId;
        this.courseId = courseId;
        this.mainCourseId = mainCourseId;
        this.expiresAt = expiresAt;
    }

    public boolean isActiveAt(Instant now) {
        return expiresAt == null || expiresAt.isAfter(now);
    }

    public void extend(Instant until) {
        this.expiresAt = Enrollment.later(expiresAt, until);
    }

    public Long getCourseId() { return courseId; }
    public Instant getExpiresAt() { return expiresAt; }
}
