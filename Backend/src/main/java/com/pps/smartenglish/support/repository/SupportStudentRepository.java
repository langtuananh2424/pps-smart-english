package com.pps.smartenglish.support.repository;

import com.pps.smartenglish.auth.domain.User;
import java.util.List;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/**
 * Tra cứu cho nhân viên hỗ trợ (FR-SUP-03). Truy vấn đọc nhiều module nên là native, giống truy vấn báo cáo;
 * chỉ trả cột cần hiển thị, không bao giờ trả password_hash.
 */
public interface SupportStudentRepository extends Repository<User, Long> {

    /**
     * [id, email, tên hiển thị, trạng thái, email_verified_at, tên đăng nhập]; chỉ tài khoản chỉ có role STUDENT (nhân sự không hiện ra);
     * q khớp email, tên đăng nhập, tên hoặc mã đơn. Tài khoản đã tự xóa hiện và tìm theo email, tên đăng nhập gốc, trạng thái DELETED.
     */
    @Query(nativeQuery = true, value = """
            SELECT u.id, COALESCE(u.deleted_email, u.email), p.display_name, u.status, u.email_verified_at,
                   COALESCE(u.deleted_username, u.username)
            FROM users u LEFT JOIN user_profiles p ON p.user_id = u.id
            WHERE u.id IN (SELECT ur.user_id FROM user_roles ur JOIN roles r ON r.id = ur.role_id WHERE r.code = 'STUDENT')
              AND NOT EXISTS (SELECT 1 FROM user_roles ur2 JOIN roles r2 ON r2.id = ur2.role_id WHERE ur2.user_id = u.id AND r2.code <> 'STUDENT')
              AND (LOWER(COALESCE(u.deleted_email, u.email)) LIKE :emailLike ESCAPE '\\' OR LOWER(p.display_name) LIKE :like ESCAPE '\\'
                   OR COALESCE(u.deleted_username, u.username) LIKE :like ESCAPE '\\'
                   OR u.id IN (SELECT o.user_id FROM orders o WHERE o.code = :code))
            ORDER BY u.id DESC LIMIT :max
            """)
    List<Object[]> search(@Param("emailLike") String emailLike, @Param("like") String like, @Param("code") String code, @Param("max") int max);

    /** [user_id, tên khóa] của quyền học đang ACTIVE, cho cột "Khóa" ở kết quả tra cứu. */
    @Query(nativeQuery = true, value = """
            SELECT e.user_id, c.title FROM user_course_enrollments e JOIN courses c ON c.id = e.course_id
            WHERE e.user_id IN (:ids) AND e.status = 'ACTIVE' ORDER BY e.user_id, e.id
            """)
    List<Object[]> courseTitles(@Param("ids") List<Long> ids);

    /** [id, email, tên hiển thị, trạng thái, email_verified_at, created_at, tên đăng nhập] của một học viên. */
    @Query(nativeQuery = true, value = """
            SELECT u.id, COALESCE(u.deleted_email, u.email), p.display_name, u.status, u.email_verified_at, u.created_at,
                   COALESCE(u.deleted_username, u.username)
            FROM users u LEFT JOIN user_profiles p ON p.user_id = u.id
            WHERE u.id = :id AND u.id IN (SELECT ur.user_id FROM user_roles ur JOIN roles r ON r.id = ur.role_id WHERE r.code = 'STUDENT')
              AND NOT EXISTS (SELECT 1 FROM user_roles ur2 JOIN roles r2 ON r2.id = ur2.role_id WHERE ur2.user_id = u.id AND r2.code <> 'STUDENT')
            """)
    List<Object[]> findStudent(@Param("id") long id);

    /** [mã khóa, tên khóa, trạng thái, bắt đầu, hết hạn]. */
    @Query(nativeQuery = true, value = """
            SELECT c.id, c.title, e.status, e.starts_at, e.expires_at
            FROM user_course_enrollments e JOIN courses c ON c.id = e.course_id
            WHERE e.user_id = :id ORDER BY e.id
            """)
    List<Object[]> enrollments(@Param("id") long id);

    /** [mã đơn, trạng thái hiệu lực (PENDING quá hạn = EXPIRED), tổng tiền, thanh toán lúc, tạo lúc], mới nhất trước. */
    @Query(nativeQuery = true, value = """
            SELECT o.code, CASE WHEN o.status = 'PENDING' AND o.expires_at <= :now THEN 'EXPIRED' ELSE o.status END,
                   o.total_vnd, o.paid_at, o.created_at
            FROM orders o WHERE o.user_id = :id ORDER BY o.id DESC LIMIT :max
            """)
    List<Object[]> recentOrders(@Param("id") long id, @Param("max") int max, @Param("now") java.time.Instant now);
}
