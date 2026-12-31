package com.pps.smartenglish.commerce.repository;

import com.pps.smartenglish.commerce.domain.Enrollment;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EnrollmentRepository extends JpaRepository<Enrollment, Long> {

    Optional<Enrollment> findByUserIdAndCourseId(Long userId, Long courseId);

    List<Enrollment> findByCourseIdAndUserIdIn(Long courseId, java.util.Collection<Long> userIds);

    /** Trong userIds, những người có đăng ký khóa ở bất kỳ trạng thái nào (chỉ người liên quan khóa mới được lộ tên). */
    @Query("select e.userId from Enrollment e where e.courseId = :courseId and e.userId in :userIds")
    java.util.List<Long> enrolledUserIds(@Param("courseId") Long courseId, @Param("userIds") java.util.Collection<Long> userIds);

    /** Trong userIds, những người còn quyền học khóa tại now (cùng luật với Enrollment.isActiveAt). */
    @Query("select e.userId from Enrollment e where e.courseId = :courseId and e.userId in :userIds and e.status = 'ACTIVE' "
            + "and (e.expiresAt is null or e.expiresAt > :now)")
    java.util.List<Long> activeUserIds(@Param("courseId") Long courseId, @Param("userIds") java.util.Collection<Long> userIds,
                                       @Param("now") java.time.Instant now);

    /** Level thuộc khóa nào thì quyền theo khóa đó (D-25). */
    @Query("select count(e) > 0 from Enrollment e, CourseLevel cl where cl.id = :levelId and e.courseId = cl.courseId "
            + "and e.userId = :userId and e.status = 'ACTIVE' and (e.expiresAt is null or e.expiresAt > :now)")
    boolean existsActive(@Param("userId") Long userId, @Param("levelId") Long levelId, @Param("now") Instant now);

    /** FR-COM-06: đã mua/được cấp vô thời hạn (mở kèm vô thời hạn vẫn mua riêng được để thi). */
    @Query("select count(e) > 0 from Enrollment e, CourseLevel cl where cl.id in :levelIds and e.courseId = cl.courseId "
            + "and e.userId = :userId and e.status = 'ACTIVE' and e.expiresAt is null and e.direct = true and e.directExpiresAt is null")
    boolean existsUnlimited(@Param("userId") Long userId, @Param("levelIds") java.util.Collection<Long> levelIds);

    @Query("select count(e) > 0 from Enrollment e where e.courseId = :courseId and e.userId = :userId "
            + "and e.status = 'ACTIVE' and (e.expiresAt is null or e.expiresAt > :now)")
    boolean existsActiveForCourse(@Param("userId") Long userId, @Param("courseId") Long courseId, @Param("now") Instant now);

    /**
     * Khóa dòng user để các đơn của cùng một người kích hoạt tuần tự (tránh trùng unique user+level khi gia hạn).
     * NO KEY UPDATE thay vì UPDATE: insert có FK tới users (idempotency_keys, ai_jobs) đã giữ KEY SHARE, UPDATE sẽ chờ nhau và deadlock.
     */
    @Query(value = "select id from users where id = :userId for no key update", nativeQuery = true)
    List<Long> lockUser(@Param("userId") Long userId);

    @Query("""
            select new com.pps.smartenglish.commerce.api.EnrolledCourse(c.id, c.slug, c.title, c.targetType, e.status, e.expiresAt, e.direct, e.directExpiresAt)
            from Enrollment e, Course c
            where e.userId = :userId and c.id = e.courseId and c.status = 'PUBLISHED'
            order by c.id
            """)
    List<com.pps.smartenglish.commerce.api.EnrolledCourse> coursesOfUser(@Param("userId") Long userId);

    @Query("""
            select new com.pps.smartenglish.commerce.api.EnrolledCourse(c.id, c.slug, c.title, c.targetType, e.status, e.expiresAt, e.direct, e.directExpiresAt)
            from Enrollment e, Course c
            where e.userId = :userId and c.id = e.courseId and c.status = 'PUBLISHED' and e.status = 'ACTIVE'
              and e.expiresAt > :now and e.expiresAt <= :until
            order by e.expiresAt, c.id
            """)
    List<com.pps.smartenglish.commerce.api.EnrolledCourse> expiringCoursesOfUser(@Param("userId") Long userId, @Param("now") java.time.Instant now,
            @Param("until") java.time.Instant until);
}
