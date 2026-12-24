package com.pps.smartenglish.catalog.repository;

import com.pps.smartenglish.catalog.domain.Course;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CourseRepository extends JpaRepository<Course, Long> {

    List<Course> findByStatusOrderByIdAsc(String status);

    Optional<Course> findBySlugAndStatus(String slug, String status);

    /** Khóa dùng bộ câu hỏi này làm bài thi (FR-EXAM-02). */
    Optional<Course> findByExamBankId(Long examBankId);

    /** Khóa đã xuất bản có dải band, để gợi ý khóa theo level (FR-GOAL-03). */
    List<Course> findByStatusAndBandFromIsNotNullOrderByBandFromAscIdAsc(String status);

    /** Khóa dòng course để các thao tác đổi topic học thử của cùng khóa chạy tuần tự (D-57). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Course c where c.id = :id")
    Optional<Course> lockById(@Param("id") Long id);

    boolean existsBySlug(String slug);

    boolean existsBySlugAndIdNot(String slug, Long id);

    /** CMS: mọi trạng thái, mới nhất trước; theo con trỏ id hoặc số trang. like rỗng = không lọc. */
    @Query("select c from Course c where c.id < :before and (:like = '' or lower(c.title) like :like escape '!') order by c.id desc")
    List<Course> findPage(@Param("before") Long before, @Param("like") String like, Pageable page);

    @Query("select count(c) from Course c where :like = '' or lower(c.title) like :like escape '!'")
    long countPage(@Param("like") String like);

    /** Khóa học viên đang học còn hạn: nguồn của lượt AI định kỳ (D-47). Rỗng = không có quyền còn hạn (ví dụ học thử). */
    @Query("select c from Course c where c.id = :courseId and exists (select 1 from Enrollment e where e.courseId = c.id "
            + "and e.userId = :userId and e.status = 'ACTIVE' and (e.expiresAt is null or e.expiresAt > :now))")
    Optional<Course> findActive(@Param("userId") Long userId, @Param("courseId") Long courseId, @Param("now") Instant now);

    /** Khóa còn quyền mua/cấp trực tiếp: được thi và có ví riêng (FR-COM-08); cùng luật với Enrollment.hasDirectAt. */
    @Query("select c from Course c where c.id = :courseId and exists (select 1 from Enrollment e where e.courseId = c.id "
            + "and e.userId = :userId and e.status = 'ACTIVE' and (e.expiresAt is null or e.expiresAt > :now) "
            + "and e.direct = true and (e.directExpiresAt is null or e.directExpiresAt > :now))")
    Optional<Course> findDirect(@Param("userId") Long userId, @Param("courseId") Long courseId, @Param("now") Instant now);

    /** Mọi khóa có ví riêng của học viên, cho /api/me/quota. */
    @Query("select c from Course c where exists (select 1 from Enrollment e where e.courseId = c.id "
            + "and e.userId = :userId and e.status = 'ACTIVE' and (e.expiresAt is null or e.expiresAt > :now) "
            + "and e.direct = true and (e.directExpiresAt is null or e.directExpiresAt > :now)) order by c.id")
    List<Course> findDirectCourses(@Param("userId") Long userId, @Param("now") Instant now);

    /** Khóa chính đang mở kèm courseId: hạn trực tiếp dài nhất trước (vô thời hạn đầu), hòa thì id nhỏ. */
    @Query("select m from Course m, BonusGrant g, Enrollment e where g.userId = :userId and g.courseId = :courseId "
            + "and (g.expiresAt is null or g.expiresAt > :now) and m.id = g.mainCourseId and e.courseId = m.id "
            + "and e.userId = :userId and e.status = 'ACTIVE' and (e.expiresAt is null or e.expiresAt > :now) "
            + "and e.direct = true and (e.directExpiresAt is null or e.directExpiresAt > :now) "
            + "order by case when coalesce(e.directExpiresAt, e.expiresAt) is null then 0 else 1 end, "
            + "coalesce(e.directExpiresAt, e.expiresAt) desc, m.id")
    List<Course> findBonusMains(@Param("userId") Long userId, @Param("courseId") Long courseId, @Param("now") Instant now);
}
