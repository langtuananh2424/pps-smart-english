package com.pps.smartenglish.auth.repository;

import com.pps.smartenglish.auth.domain.User;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface UserRepository extends JpaRepository<User, Long> {

    /**
     * Khóa dòng đến hết transaction, không nạp entity: mọi đường ghi User gọi trước lần nạp đầu tiên. "no key update" vì
     * "for update" chặn khóa ngoại (audit_logs.actor_id), hai admin khóa nhau sẽ deadlock.
     */
    @Query(value = "select id from users where id = :id for no key update", nativeQuery = true)
    List<Long> lockRow(@Param("id") Long id);

    /** Như lockRow cho nhiều người, luôn theo id tăng dần để hai transaction chung người không khóa ngược nhau. */
    @Query(value = "select id from users where id in (:ids) order by id for no key update", nativeQuery = true)
    List<Long> lockRows(@Param("ids") java.util.Collection<Long> ids);

    /** Lấy id không nạp entity, để khóa dòng rồi mới nạp. */
    @Query("select u.id from User u where u.email = :email")
    Optional<Long> idByEmail(@Param("email") String email);

    @Query("select u.id from User u where u.username = :username")
    Optional<Long> idByUsername(@Param("username") String username);

    Optional<User> findByEmail(String email);

    Optional<User> findByUsername(String username);

    boolean existsByUsername(String username);

    java.util.List<User> findByUsernameIn(java.util.Collection<String> usernames);

    boolean existsByEmail(String email);

    java.util.List<User> findByEmailIn(java.util.Collection<String> emails);

    @Query("select u.setupPending from User u where u.id = :id")
    java.util.Optional<Boolean> setupPending(@Param("id") Long id);

    /** Điều kiện email_verified_at IS NULL giữ nguyên thời điểm xác thực đầu tiên. */
    @Transactional
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update User u set u.emailVerifiedAt = :now where u.id = :id and u.emailVerifiedAt is null")
    int markVerified(@Param("id") Long id, @Param("now") Instant now);

    /**
     * Học viên đăng ký trong [start, end) theo ngày của múi giờ zone: [ngày, số đăng ký, số đã xác thực email].
     * Gom ngày bằng AT TIME ZONE ngay trong SQL; truy vấn con để GROUP BY theo cột đã tính, không lặp biểu thức
     * (mỗi tham số :zone là một tham số khác nhau, PostgreSQL sẽ không coi hai biểu thức là một).
     * Dùng TO_CHAR thay vì CAST AS date: H2 đổi ngày về múi giờ của phiên (JVM) khi CAST nên kết quả đổi theo máy chạy.
     */
    @Query(nativeQuery = true, value = """
            SELECT d, COUNT(*), COUNT(verified_at) FROM (
                SELECT TO_CHAR(created_at AT TIME ZONE CAST(:zone AS varchar(64)), 'YYYY-MM-DD') AS d, email_verified_at AS verified_at
                FROM users WHERE id IN (SELECT ur.user_id FROM user_roles ur JOIN roles r ON r.id = ur.role_id WHERE r.code = 'STUDENT')
                  AND created_at >= :start AND created_at < :end) t
            GROUP BY d ORDER BY d
            """)
    List<Object[]> registrationsByDay(@Param("zone") String zone, @Param("start") Instant start, @Param("end") Instant end);
}
