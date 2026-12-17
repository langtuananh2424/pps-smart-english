package com.pps.smartenglish.classroom.repository;

import com.pps.smartenglish.classroom.domain.ClassMember;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ClassMemberRepository extends JpaRepository<ClassMember, Long> {

    long countByClassIdAndStatus(Long classId, String status);

    boolean existsByClassIdAndUserIdAndStatus(Long classId, Long userId, String status);

    Optional<ClassMember> findByClassIdAndUserIdAndStatus(Long classId, Long userId, String status);

    List<ClassMember> findByClassIdAndStatus(Long classId, String status);

    List<ClassMember> findByClassIdOrderByIdAsc(Long classId);

    List<ClassMember> findByUserIdOrderByIdDesc(Long userId);

    List<ClassMember> findByUserIdAndStatus(Long userId, String status);

    List<ClassMember> findByCourseIdAndStatusAndUserIdIn(Long courseId, String status, Collection<Long> userIds);

    /** [course id, tên khóa, ngày mua]: khóa có lớp học viên đã mua còn hạn mà chưa có lớp (cùng điều kiện danh sách chờ). */
    @Query(nativeQuery = true, value = """
            SELECT e.course_id, c.title, e.created_at
            FROM user_course_enrollments e JOIN courses c ON c.id = e.course_id AND c.delivery_mode = 'CLASS_BASED'
            WHERE e.user_id = :userId AND e.status = 'ACTIVE' AND (e.expires_at IS NULL OR e.expires_at > :now)
              AND NOT EXISTS (SELECT 1 FROM class_members m WHERE m.user_id = e.user_id AND m.course_id = e.course_id
                              AND m.status IN ('ACTIVE', 'COMPLETED'))
            ORDER BY e.created_at, e.id
            """)
    List<Object[]> waitingOf(@Param("userId") long userId, @Param("now") Instant now);

    /** Đã mua khóa có lớp, còn hạn, chưa có lớp (FR-CLS-02); bỏ tài khoản đã tự xóa. like rỗng = không lọc, khớp tên, email, tên đăng nhập. */
    String WAITING = """
            FROM user_course_enrollments e
            JOIN courses c ON c.id = e.course_id AND c.delivery_mode = 'CLASS_BASED'
            JOIN users u ON u.id = e.user_id LEFT JOIN user_profiles p ON p.user_id = e.user_id
            WHERE e.status = 'ACTIVE' AND (e.expires_at IS NULL OR e.expires_at > :now) AND u.status <> 'DELETED'
              AND (:courseId = 0 OR e.course_id = :courseId)
              AND (:like = '' OR LOWER(p.display_name) LIKE :like ESCAPE '!' OR LOWER(u.email) LIKE :like ESCAPE '!' OR u.username LIKE :like ESCAPE '!')
              AND NOT EXISTS (SELECT 1 FROM class_members m WHERE m.user_id = e.user_id AND m.course_id = e.course_id
                              AND m.status IN ('ACTIVE', 'COMPLETED'))
            """;

    /** Chờ lâu nhất trước (D-180): keyset theo (ngày mua, id) hoặc OFFSET. [enrollment id, user id, tên hiển thị, email, course id, tên khóa, ngày mua]. */
    @Query(nativeQuery = true, value = "SELECT e.id, e.user_id, p.display_name, COALESCE(u.email, u.username), e.course_id, c.title, e.created_at " + WAITING + """
              AND (e.created_at > :afterAt OR (e.created_at = :afterAt AND e.id > :afterId))
            ORDER BY e.created_at, e.id LIMIT :max OFFSET :skip
            """)
    List<Object[]> waiting(@Param("courseId") long courseId, @Param("like") String like, @Param("now") Instant now,
                           @Param("afterAt") Instant afterAt, @Param("afterId") long afterId, @Param("max") int max, @Param("skip") int skip);

    @Query(nativeQuery = true, value = "SELECT COUNT(*) " + WAITING)
    long countWaiting(@Param("courseId") long courseId, @Param("like") String like, @Param("now") Instant now);
}
