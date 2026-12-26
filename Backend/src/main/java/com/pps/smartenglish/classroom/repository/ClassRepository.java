package com.pps.smartenglish.classroom.repository;

import com.pps.smartenglish.classroom.domain.ClassRoom;
import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ClassRepository extends JpaRepository<ClassRoom, Long> {

    /** Khóa dòng lớp: tuần tự hóa xếp, chuyển, đổi giáo viên của cùng một lớp (kiểm sĩ số, một giáo viên chính). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from ClassRoom c where c.id = :id")
    Optional<ClassRoom> lockById(@Param("id") long id);

    boolean existsByCourseId(Long courseId);

    /** courseId = 0, status hoặc like rỗng là không lọc; like khớp tên lớp hoặc tên giáo viên chính đang phụ trách. */
    String LIST_FILTER = """
            (:courseId = 0 OR c.course_id = :courseId) AND (:status = '' OR c.status = :status)
              AND (:like = '' OR LOWER(c.name) LIKE :like ESCAPE '!' OR EXISTS (
                SELECT 1 FROM class_staff s JOIN user_profiles p ON p.user_id = s.user_id
                WHERE s.class_id = c.id AND s.role = 'TEACHER' AND s.revoked_at IS NULL AND s.assigned_from <= :today
                  AND (s.assigned_to IS NULL OR s.assigned_to >= :today) AND LOWER(p.display_name) LIKE :like ESCAPE '!'))
            """;

    @Query(nativeQuery = true, value = "SELECT * FROM classes c WHERE c.id < :before AND " + LIST_FILTER
            + " ORDER BY c.id DESC LIMIT :max OFFSET :skip")
    List<ClassRoom> page(@Param("courseId") long courseId, @Param("status") String status, @Param("like") String like,
                         @Param("today") LocalDate today, @Param("before") long before, @Param("max") int max, @Param("skip") int skip);

    @Query(nativeQuery = true, value = "SELECT COUNT(*) FROM classes c WHERE " + LIST_FILTER)
    long countPage(@Param("courseId") long courseId, @Param("status") String status, @Param("like") String like,
                   @Param("today") LocalDate today);

    /** Lớp mà người này đang là giáo viên hoặc trợ giảng (đang phụ trách vào ngày today). */
    @Query(nativeQuery = true, value = """
            SELECT * FROM classes c WHERE c.id IN (
              SELECT s.class_id FROM class_staff s WHERE s.user_id = :userId AND s.revoked_at IS NULL
                AND s.assigned_from <= :today AND (s.assigned_to IS NULL OR s.assigned_to >= :today))
            ORDER BY c.id DESC
            """)
    List<ClassRoom> taughtBy(@Param("userId") long userId, @Param("today") LocalDate today);

    /** Lớp học viên đang học hoặc đã hoàn thành. */
    @Query(nativeQuery = true, value = """
            SELECT * FROM classes c WHERE c.id IN (
              SELECT m.class_id FROM class_members m WHERE m.user_id = :userId AND m.status IN ('ACTIVE', 'COMPLETED'))
            ORDER BY c.id DESC
            """)
    List<ClassRoom> attendedBy(@Param("userId") long userId);

    /** [class_id, số học viên ACTIVE]. */
    @Query(nativeQuery = true, value = """
            SELECT m.class_id, COUNT(*) FROM class_members m
            WHERE m.class_id IN (:ids) AND m.status = 'ACTIVE' GROUP BY m.class_id
            """)
    List<Object[]> activeCounts(@Param("ids") Collection<Long> ids);

    /** [class_id, user_id, tên hiển thị] giáo viên chính đang phụ trách. */
    @Query(nativeQuery = true, value = """
            SELECT s.class_id, s.user_id, p.display_name FROM class_staff s LEFT JOIN user_profiles p ON p.user_id = s.user_id
            WHERE s.class_id IN (:ids) AND s.role = 'TEACHER' AND s.revoked_at IS NULL
              AND s.assigned_from <= :today AND (s.assigned_to IS NULL OR s.assigned_to >= :today)
            """)
    List<Object[]> teachers(@Param("ids") Collection<Long> ids, @Param("today") LocalDate today);

    /** [id, tiêu đề, slug, trạng thái] các khóa có lớp. */
    @Query(nativeQuery = true, value = """
            SELECT c.id, c.title, c.slug, c.status FROM courses c WHERE c.delivery_mode = 'CLASS_BASED' ORDER BY c.title, c.id
            """)
    List<Object[]> classCourses();

    /** [id, tên hiển thị, email (không có thì tên đăng nhập)] người đang hoạt động có vai role, sắp theo tên. */
    @Query(nativeQuery = true, value = """
            SELECT u.id, p.display_name, COALESCE(u.email, u.username) FROM users u LEFT JOIN user_profiles p ON p.user_id = u.id
            WHERE u.status = 'ACTIVE' AND EXISTS (SELECT 1 FROM user_roles ur JOIN roles r ON r.id = ur.role_id
                                                  WHERE ur.user_id = u.id AND r.code = :role)
            ORDER BY LOWER(COALESCE(p.display_name, u.email)), u.id
            """)
    List<Object[]> staffCandidates(@Param("role") String role);

    /** Khóa dòng users theo thứ tự id tăng dần: tuần tự hóa kiểm trùng giờ của cùng một người (hai luồng không cùng qua được). */
    @Query(nativeQuery = true, value = "SELECT u.id FROM users u WHERE u.id IN (:ids) ORDER BY u.id FOR NO KEY UPDATE")
    List<Long> lockUsersNoKey(@Param("ids") Collection<Long> ids);

    /** Bản cho H2 (không có FOR NO KEY UPDATE). */
    @Query(nativeQuery = true, value = "SELECT u.id FROM users u WHERE u.id IN (:ids) ORDER BY u.id FOR UPDATE")
    List<Long> lockUsers(@Param("ids") Collection<Long> ids);

    /** Id các lớp OPEN, lọc theo khóa và lớp (0 = không lọc). */
    @Query(nativeQuery = true, value = """
            SELECT c.id FROM classes c WHERE c.status = 'OPEN' AND (:courseId = 0 OR c.course_id = :courseId) AND (:classId = 0 OR c.id = :classId)
            """)
    List<Long> openIds(@Param("courseId") long courseId, @Param("classId") long classId);

    /** [id, tên khóa]. */
    @Query(nativeQuery = true, value = "SELECT c.id, c.title FROM courses c WHERE c.id IN (:ids)")
    List<Object[]> courseTitles(@Param("ids") Collection<Long> ids);

    /** Id các tài khoản đã bị xóa trong ids. */
    @Query(nativeQuery = true, value = "SELECT u.id FROM users u WHERE u.id IN (:ids) AND u.status = 'DELETED'")
    List<Long> deletedIds(@Param("ids") Collection<Long> ids);

    /** [id, tên hiển thị, email (không có thì tên đăng nhập)] của các tài khoản. */
    @Query(nativeQuery = true, value = """
            SELECT u.id, p.display_name, COALESCE(u.email, u.username) FROM users u LEFT JOIN user_profiles p ON p.user_id = u.id WHERE u.id IN (:ids)
            """)
    List<Object[]> people(@Param("ids") Collection<Long> ids);
}
