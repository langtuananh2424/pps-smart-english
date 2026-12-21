package com.pps.smartenglish.classroom.repository;

import com.pps.smartenglish.classroom.domain.ClassSession;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** FR-CLS-09: truy vấn danh sách người dạy; trang sắp theo số buổi tuần nên tổng hợp trong SQL. */
public interface TeacherRosterRepository extends Repository<ClassSession, Long> {

    /** Người dạy ACTIVE có một trong các vai roles; like rỗng = không lọc, khớp tên hiển thị hoặc tên đăng nhập. */
    String ROSTER = """
            FROM users u LEFT JOIN user_profiles p ON p.user_id = u.id
            WHERE u.status = 'ACTIVE'
              AND EXISTS (SELECT 1 FROM user_roles ur JOIN roles r ON r.id = ur.role_id WHERE ur.user_id = u.id AND r.code IN (:roles))
              AND (:like = '' OR LOWER(COALESCE(p.display_name, '')) LIKE :like ESCAPE '!' OR LOWER(COALESCE(u.username, '')) LIKE :like ESCAPE '!')
            """;

    /** [user id, tên hiển thị, tên đăng nhập, số buổi tuần của lớp OPEN, khớp lịch học] ít buổi nhất trước, rồi theo tên. */
    @Query(nativeQuery = true, value = """
            SELECT u.id, p.display_name, u.username,
                   (SELECT COUNT(*) FROM class_sessions s JOIN classes c ON c.id = s.class_id AND c.status = 'OPEN'
                    WHERE s.taught_by = u.id AND s.status = 'SCHEDULED'
                      AND s.kind IN ('GROUP', 'TUTORING') AND s.starts_at >= :weekFrom AND s.starts_at < :weekTo) AS week_load
            """ + ROSTER + """
            ORDER BY week_load, LOWER(COALESCE(p.display_name, u.username, '')), u.id LIMIT :max OFFSET :skip
            """)
    List<Object[]> page(@Param("roles") Collection<String> roles, @Param("like") String like, @Param("weekFrom") Instant weekFrom,
                        @Param("weekTo") Instant weekTo, @Param("max") int max, @Param("skip") int skip);

    @Query(nativeQuery = true, value = "SELECT COUNT(*) " + ROSTER)
    long count(@Param("roles") Collection<String> roles, @Param("like") String like);

    /** [user id, mã vai trò] của các người trong trang. */
    @Query(nativeQuery = true, value = """
            SELECT ur.user_id, r.code FROM user_roles ur JOIN roles r ON r.id = ur.role_id
            WHERE ur.user_id IN (:ids) AND r.code IN ('TEACHER', 'ASSISTANT') ORDER BY ur.user_id, r.code
            """)
    List<Object[]> rolesOf(@Param("ids") Collection<Long> ids);

    /** [user id, class id, tên lớp, vai trong lớp]: phân công còn hiệu lực hôm nay trên lớp OPEN (cùng định nghĩa với ClassRepository.teachers). */
    @Query(nativeQuery = true, value = """
            SELECT s.user_id, c.id, c.name, s.role FROM class_staff s JOIN classes c ON c.id = s.class_id
            WHERE s.user_id IN (:ids) AND c.status = 'OPEN' AND s.revoked_at IS NULL
              AND s.assigned_from <= :today AND (s.assigned_to IS NULL OR s.assigned_to >= :today)
            ORDER BY s.user_id, LOWER(c.name), c.id, s.role
            """)
    List<Object[]> liveClasses(@Param("ids") Collection<Long> ids, @Param("today") LocalDate today);

    /** Buổi SCHEDULED của nhiều người dạy bắt đầu trong [from, to): nguồn khung giờ dạy. */
    @Query("select s from ClassSession s where s.taughtBy in :ids and s.status = 'SCHEDULED' and s.startsAt >= :from and s.startsAt < :to "
            + "and s.classId in (select c.id from ClassRoom c where c.status = 'OPEN') order by s.startsAt, s.id")
    List<ClassSession> upcomingOf(@Param("ids") Collection<Long> ids, @Param("from") Instant from, @Param("to") Instant to);
}
