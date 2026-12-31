package com.pps.smartenglish.commerce.domain;

import com.pps.smartenglish.shared.domain.Auditable;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** Quyền học một khóa (D-25). Mỗi (user, khóa) một dòng; mua lại thì sửa dòng cũ (gia hạn). */
@Entity
@Table(name = "user_course_enrollments")
public class Enrollment extends Auditable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false, updatable = false)
    private Long userId;

    @Column(name = "course_id", nullable = false, updatable = false)
    private Long courseId;

    @Column(name = "order_id")
    private Long orderId;

    @Column(nullable = false)
    private String status = "ACTIVE";

    @Column(name = "starts_at", nullable = false, updatable = false)
    private Instant startsAt;

    /** null = không giới hạn. */
    @Column(name = "expires_at")
    private Instant expiresAt;

    /** false: chỉ có quyền mở kèm (FR-COM-08), không được thi, không có ví riêng. */
    @Column(nullable = false)
    private boolean direct = true;

    /** Hạn mua/cấp trực tiếp khi mở kèm kéo expiresAt dài hơn; null = chính là expiresAt. */
    @Column(name = "direct_expires_at")
    private Instant directExpiresAt;

    protected Enrollment() {}

    public Enrollment(Long userId, Long courseId, Long orderId, Instant startsAt, Instant expiresAt) {
        this.userId = userId;
        this.courseId = courseId;
        this.orderId = orderId;
        this.startsAt = startsAt;
        this.expiresAt = expiresAt;
    }

    public static Enrollment bonus(Long userId, Long courseId, Long orderId, Instant now, Instant until) {
        var e = new Enrollment(userId, courseId, orderId, now, until);
        e.direct = false;
        return e;
    }

    /** Mua hoặc kích hoạt trực tiếp: expiresAt tính từ hạn thực tế nên cũng là hạn trực tiếp. */
    public void renew(Long orderId, Instant expiresAt) {
        this.orderId = orderId;
        this.status = "ACTIVE";
        this.expiresAt = expiresAt;
        this.direct = true;
        this.directExpiresAt = null;
    }

    /** D-206: giáo vụ cấp hạn tới một ngày; giữ order_id cũ để không mất dấu đơn mua. Hạn mở kèm dài hơn thì giữ. */
    public void extendTo(Instant until, Instant now) {
        if (isActiveAt(now) && (expiresAt == null || expiresAt.isAfter(until))) {
            this.directExpiresAt = until;
        } else {
            this.expiresAt = until;
            this.directExpiresAt = null;
        }
        this.status = "ACTIVE";
        this.direct = true;
    }

    /** Mở kèm: lấy hạn muộn hơn, không cộng dồn; until null = không giới hạn. */
    public void extendByBonus(Instant until, Instant now) {
        if (direct && directExpiresAt == null) {
            directExpiresAt = expiresAt; // ghim hạn trực tiếp trước khi hạn thực tế dài thêm
        }
        this.expiresAt = isActiveAt(now) ? later(expiresAt, until) : until;
        this.status = "ACTIVE";
    }

    /** Hạn muộn hơn; null là không giới hạn nên luôn thắng. */
    public static Instant later(Instant a, Instant b) {
        return a == null || b == null ? null : a.isAfter(b) ? a : b;
    }

    public Long getUserId() { return userId; }
    public Instant getExpiresAt() { return expiresAt; }

    public Instant getDirectExpiry() { return directExpiresAt != null ? directExpiresAt : expiresAt; }

    /** Còn quyền mua/cấp trực tiếp (cùng luật với CourseRepository.findDirect). */
    public boolean hasDirectAt(Instant now) {
        return direct && isActiveAt(now) && (directExpiresAt == null || directExpiresAt.isAfter(now));
    }

    /** Còn quyền học tại thời điểm now (cùng luật với EnrollmentRepository.existsActive). */
    public boolean isActiveAt(Instant now) {
        return "ACTIVE".equals(status) && (expiresAt == null || expiresAt.isAfter(now));
    }
}
