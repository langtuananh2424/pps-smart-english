package com.pps.smartenglish.support.repository;

import com.pps.smartenglish.support.domain.SupportTicket;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Mọi đổi trạng thái là một UPDATE có điều kiện: hai nhân viên bấm nhận cùng lúc chỉ một người thắng. */
public interface SupportTicketRepository extends JpaRepository<SupportTicket, Long> {

    /** Bộ lọc của hộp thư, dùng chung cho danh sách và đếm tổng. key là mẫu LIKE đã escape bằng '!', ticketId là mã ticket gõ trong ô tìm (0 = không). */
    String INBOX_FILTER = """
            (:status = '' OR t.status = :status)
              AND (:assignee = 0 OR (:assignee = -1 AND t.assigned_to IS NULL) OR t.assigned_to = :assignee)
              AND (:key = '' OR t.id = :ticketId OR LOWER(t.subject) LIKE :key ESCAPE '!' OR LOWER(u.email) LIKE :key ESCAPE '!'
                   OR u.username LIKE :key ESCAPE '!' OR LOWER(p.display_name) LIKE :key ESCAPE '!')
            """;

    /** Luôn kèm userId: ticket của người khác coi như không tồn tại. */
    Optional<SupportTicket> findByIdAndUserId(Long id, Long userId);

    Optional<SupportTicket> findFirstByUserIdAndStatusNotOrderByIdDesc(Long userId, String status);

    List<SupportTicket> findByUserIdOrderByIdDesc(Long userId, Pageable page);

    /** Nhận xử lý: ticket mở, hoặc đang xử lý bởi chính người này (gọi lại không lỗi). 0 dòng = đã có người khác nhận hoặc đã đóng. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update SupportTicket t set t.status = 'IN_PROGRESS', t.assignedTo = :staff, t.updatedAt = :now "
            + "where t.id = :id and (t.status = 'OPEN' or (t.status = 'IN_PROGRESS' and t.assignedTo = :staff))")
    int claim(@Param("id") Long id, @Param("staff") Long staff, @Param("now") Instant now);

    /** Học viên nhắn tiếp vào ticket đã đóng thì mở lại, ai cũng nhận được. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update SupportTicket t set t.status = 'OPEN', t.assignedTo = null, t.closedAt = null, t.updatedAt = :now "
            + "where t.id = :id and t.status = 'CLOSED'")
    int reopen(@Param("id") Long id, @Param("now") Instant now);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update SupportTicket t set t.status = 'CLOSED', t.closedAt = :now, t.updatedAt = :now "
            + "where t.id = :id and t.status <> 'CLOSED'")
    int close(@Param("id") Long id, @Param("now") Instant now);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update SupportTicket t set t.lastMessageAt = :now, t.updatedAt = :now where t.id = :id")
    int touch(@Param("id") Long id, @Param("now") Instant now);

    /**
     * Danh sách cho nhân viên: [id, tiêu đề, trạng thái, mã học viên, email, tên hiển thị, người nhận, tin nhắn cuối, tạo lúc,
     * tên người nhận]. status '' = mọi trạng thái (không dùng NULL vì PostgreSQL không suy ra kiểu tham số null).
     * assignee 0 = mọi người, -1 = chưa ai nhận, khác = mã người nhận. Con trỏ theo id giảm dần.
     */
    @Query(nativeQuery = true, value = """
            SELECT t.id, t.subject, t.status, t.user_id, COALESCE(u.email, u.username), p.display_name, t.assigned_to, t.last_message_at, t.created_at,
                   COALESCE(ap.display_name, au.email, au.username)
            FROM support_tickets t JOIN users u ON u.id = t.user_id LEFT JOIN user_profiles p ON p.user_id = u.id
            LEFT JOIN users au ON au.id = t.assigned_to LEFT JOIN user_profiles ap ON ap.user_id = au.id
            WHERE t.id < :before AND\s""" + INBOX_FILTER + " ORDER BY t.id DESC LIMIT :max OFFSET :skip")
    List<Object[]> staffPage(@Param("status") String status, @Param("assignee") long assignee, @Param("key") String key,
                             @Param("ticketId") long ticketId, @Param("before") long before, @Param("max") int max, @Param("skip") int skip);

    @Query(nativeQuery = true, value = """
            SELECT COUNT(*) FROM support_tickets t JOIN users u ON u.id = t.user_id LEFT JOIN user_profiles p ON p.user_id = u.id
            WHERE\s""" + INBOX_FILTER)
    long countInbox(@Param("status") String status, @Param("assignee") long assignee, @Param("key") String key,
                    @Param("ticketId") long ticketId);

    /** [mã, tên hiển thị hoặc email] của mọi nhân viên đang hoặc đã nhận ticket, theo tên. */
    @Query(nativeQuery = true, value = """
            SELECT DISTINCT au.id, COALESCE(ap.display_name, au.email, au.username) AS name
            FROM support_tickets t JOIN users au ON au.id = t.assigned_to LEFT JOIN user_profiles ap ON ap.user_id = au.id
            ORDER BY name
            """)
    List<Object[]> assignees();

    /** Cùng cột với staffPage cho một ticket. */
    @Query(nativeQuery = true, value = """
            SELECT t.id, t.subject, t.status, t.user_id, COALESCE(u.email, u.username), p.display_name, t.assigned_to, t.last_message_at, t.created_at,
                   COALESCE(ap.display_name, au.email, au.username)
            FROM support_tickets t JOIN users u ON u.id = t.user_id LEFT JOIN user_profiles p ON p.user_id = u.id
            LEFT JOIN users au ON au.id = t.assigned_to LEFT JOIN user_profiles ap ON ap.user_id = au.id
            WHERE t.id = :id
            """)
    List<Object[]> staffRow(@Param("id") long id);

    /** Cùng cột với staffPage: ticket của một học viên cho hồ sơ (FR-SUP-03), mới nhất trước. */
    @Query(nativeQuery = true, value = """
            SELECT t.id, t.subject, t.status, t.user_id, COALESCE(u.email, u.username), p.display_name, t.assigned_to, t.last_message_at, t.created_at,
                   COALESCE(ap.display_name, au.email, au.username)
            FROM support_tickets t JOIN users u ON u.id = t.user_id LEFT JOIN user_profiles p ON p.user_id = u.id
            LEFT JOIN users au ON au.id = t.assigned_to LEFT JOIN user_profiles ap ON ap.user_id = au.id
            WHERE t.user_id = :userId
            ORDER BY t.id DESC LIMIT :max
            """)
    List<Object[]> studentRows(@Param("userId") long userId, @Param("max") int max);
}
