package com.pps.smartenglish.classroom.repository;

import com.pps.smartenglish.classroom.domain.Assignment;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AssignmentRepository extends JpaRepository<Assignment, Long> {
    // "điểm máy" = coalesce(machine_score, score): score đã bị điểm giáo viên sửa ghi đè (D-166), điểm cuối lấy từ grade_overrides.

    Optional<Assignment> findByIdAndClassId(Long id, Long classId);

    /** SELECT ... FOR UPDATE: tuần tự hóa các request cùng bài giao (chạy cả H2 và PostgreSQL). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Assignment a where a.id = :id")
    Optional<Assignment> lockById(@Param("id") Long id);

    List<Assignment> findByClassIdOrderByIdDesc(Long classId, Pageable page);

    /** Bài còn hiệu lực của lớp mà học viên là người nhận (cả lớp, hoặc có tên trong danh sách riêng). */
    @Query("select a from Assignment a where a.classId = :classId and a.status = 'ACTIVE' "
            + "and (not exists (select 1 from AssignmentTarget t where t.assignmentId = a.id) "
            + "or exists (select 1 from AssignmentTarget t where t.assignmentId = a.id and t.userId = :userId)) order by a.id desc")
    List<Assignment> forStudentInClass(@Param("classId") Long classId, @Param("userId") Long userId, Pageable page);

    /** Mọi bài còn hiệu lực của các lớp học viên đang học. */
    @Query("select a from Assignment a where a.status = 'ACTIVE' "
            + "and a.classId in (select m.classId from ClassMember m where m.userId = :userId and m.status = 'ACTIVE') "
            + "and (not exists (select 1 from AssignmentTarget t where t.assignmentId = a.id) "
            + "or exists (select 1 from AssignmentTarget t where t.assignmentId = a.id and t.userId = :userId)) order by a.dueAt desc, a.id desc")
    List<Assignment> forStudent(@Param("userId") Long userId, Pageable page);

    /** Học viên đang học lớp của bài và là người nhận của bài còn hiệu lực. */
    @Query("select count(a) > 0 from Assignment a where a.id = :id and a.status = 'ACTIVE' "
            + "and a.classId in (select m.classId from ClassMember m where m.userId = :userId and m.status = 'ACTIVE') "
            + "and (not exists (select 1 from AssignmentTarget t where t.assignmentId = a.id) "
            + "or exists (select 1 from AssignmentTarget t where t.assignmentId = a.id and t.userId = :userId))")
    boolean isRecipient(@Param("id") Long id, @Param("userId") Long userId);

    /** Như isRecipient nhưng không đòi bài còn hiệu lực: người nhận vẫn xem được bài đã hủy (D-153). */
    @Query("select count(a) > 0 from Assignment a where a.id = :id "
            + "and a.classId in (select m.classId from ClassMember m where m.userId = :userId and m.status = 'ACTIVE') "
            + "and (not exists (select 1 from AssignmentTarget t where t.assignmentId = a.id) "
            + "or exists (select 1 from AssignmentTarget t where t.assignmentId = a.id and t.userId = :userId))")
    boolean isRecipientAnyStatus(@Param("id") Long id, @Param("userId") Long userId);

    /** Như isRecipientOfQuestion nhưng mọi trạng thái: xem đề của bài đã hủy (D-153). */
    @Query("select count(a) > 0 from Assignment a where a.id = :id and a.questionId = :questionId "
            + "and a.classId in (select m.classId from ClassMember m where m.userId = :userId and m.status = 'ACTIVE') "
            + "and (not exists (select 1 from AssignmentTarget t where t.assignmentId = a.id) "
            + "or exists (select 1 from AssignmentTarget t where t.assignmentId = a.id and t.userId = :userId))")
    boolean isRecipientOfQuestionAnyStatus(@Param("id") Long id, @Param("userId") Long userId, @Param("questionId") Long questionId);

    /** Như isRecipient, và bài phải giao đúng câu Viết/Nói này (D-130). */
    @Query("select count(a) > 0 from Assignment a where a.id = :id and a.questionId = :questionId and a.status = 'ACTIVE' "
            + "and a.classId in (select m.classId from ClassMember m where m.userId = :userId and m.status = 'ACTIVE') "
            + "and (not exists (select 1 from AssignmentTarget t where t.assignmentId = a.id) "
            + "or exists (select 1 from AssignmentTarget t where t.assignmentId = a.id and t.userId = :userId))")
    boolean isRecipientOfQuestion(@Param("id") Long id, @Param("userId") Long userId, @Param("questionId") Long questionId);

    /** Học viên có bài giao cả bộ còn hiệu lực cho bộ này (mở riêng bài đó dù unit chưa mở, FR-ASG-01). Bài giao một câu không mở cả bộ. */
    @Query("select count(a) > 0 from Assignment a where a.bankId = :bankId and a.questionId is null and a.status = 'ACTIVE' "
            + "and a.classId in (select m.classId from ClassMember m where m.userId = :userId and m.status = 'ACTIVE') "
            + "and (not exists (select 1 from AssignmentTarget t where t.assignmentId = a.id) "
            + "or exists (select 1 from AssignmentTarget t where t.assignmentId = a.id and t.userId = :userId))")
    boolean isBankAssigned(@Param("bankId") Long bankId, @Param("userId") Long userId);

    /** D-155, D-162: như isBankAssigned nhưng chỉ bài giao có chế độ hiệu lực Thi (của bài, hoặc của bộ khi bài không đặt) mà học viên chưa nộp. */
    @Query("select count(a) > 0 from Assignment a where a.bankId = :bankId and a.questionId is null and a.status = 'ACTIVE' "
            + "and (a.mode = 'EXAM' or (a.mode is null and exists (select 1 from QuestionBank b where b.id = a.bankId and b.mode = 'EXAM'))) "
            + "and not exists (select 1 from StudentAttempt s where s.assignmentId = a.id and s.userId = :userId and s.submittedAt is not null and s.completesBank = true) "
            + "and a.classId in (select m.classId from ClassMember m where m.userId = :userId and m.status = 'ACTIVE') "
            + "and (not exists (select 1 from AssignmentTarget t where t.assignmentId = a.id) "
            + "or exists (select 1 from AssignmentTarget t where t.assignmentId = a.id and t.userId = :userId))")
    boolean isExamAssigned(@Param("bankId") Long bankId, @Param("userId") Long userId);

    /** D-155: đã có học viên bắt đầu lượt của bài giao này (khóa đổi chế độ). */
    @Query("select count(s) > 0 from StudentAttempt s where s.assignmentId = :id")
    boolean hasAttempts(@Param("id") Long id);

    /** Như isBankAssigned nhưng mọi trạng thái: chỉ để xem lại bộ đã giao (D-153). */
    @Query("select count(a) > 0 from Assignment a where a.bankId = :bankId and a.questionId is null "
            + "and a.classId in (select m.classId from ClassMember m where m.userId = :userId and m.status = 'ACTIVE') "
            + "and (not exists (select 1 from AssignmentTarget t where t.assignmentId = a.id) "
            + "or exists (select 1 from AssignmentTarget t where t.assignmentId = a.id and t.userId = :userId))")
    boolean isBankAssignedAnyStatus(@Param("bankId") Long bankId, @Param("userId") Long userId);

    @Query("select a from Assignment a where a.status = 'ACTIVE' and a.remindedAt is null and a.dueAt > :now and a.dueAt <= :until")
    List<Assignment> dueForReminder(@Param("now") Instant now, @Param("until") Instant until);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update Assignment a set a.remindedAt = :now where a.id = :id and a.remindedAt is null and a.status = 'ACTIVE'")
    int claimReminder(@Param("id") Long id, @Param("now") Instant now);

    /** [id, tên bộ câu hỏi, chế độ của bộ]. */
    @Query(nativeQuery = true, value = "SELECT b.id, b.title, b.mode FROM question_banks b WHERE b.id IN (:ids)")
    List<Object[]> bankTitles(@Param("ids") Collection<Long> ids);

    /** Người nhận của bài: danh sách riêng nếu có, không thì học viên đang học lớp. */
    @Query(nativeQuery = true, value = """
            SELECT t.user_id FROM assignment_targets t WHERE t.assignment_id = :id
            UNION
            SELECT m.user_id FROM class_members m WHERE m.class_id = :classId AND m.status = 'ACTIVE'
              AND NOT EXISTS (SELECT 1 FROM assignment_targets t2 WHERE t2.assignment_id = :id)
            """)
    List<Long> recipientIds(@Param("id") Long id, @Param("classId") Long classId);

    /**
     * [user_id, tên hiển thị, attempt id, nộp lúc, điểm máy, điểm tối đa, result_mode của lượt, assignment id] của từng người nhận của các bài; lượt đã nộp ĐẦU TIÊN có completes_bank (bài thường chỉ có một; bài Luyện ép làm lại được, D-143; lượt theo phần chỉ tính khi đã đủ mọi phần, D-224), null nếu chưa nộp.
     * Người nhận tính như recipientIds. Theo bài rồi theo user_id.
     */
    @Query(nativeQuery = true, value = """
            SELECT u.user_id, p.display_name, x.id, x.submitted_at, coalesce(x.machine_score, x.score), x.max_score, x.result_mode, u.aid FROM (
              SELECT t.assignment_id AS aid, t.user_id FROM assignment_targets t WHERE t.assignment_id IN (:ids)
              UNION
              SELECT s.id, m.user_id FROM assignments s JOIN class_members m ON m.class_id = s.class_id AND m.status = 'ACTIVE'
              WHERE s.id IN (:ids) AND NOT EXISTS (SELECT 1 FROM assignment_targets t2 WHERE t2.assignment_id = s.id)
            ) u LEFT JOIN user_profiles p ON p.user_id = u.user_id
            LEFT JOIN LATERAL (SELECT a.id, a.submitted_at, a.machine_score, a.score, a.max_score, a.result_mode FROM student_exercise_attempts a
                WHERE a.assignment_id = u.aid AND a.user_id = u.user_id AND a.submitted_at IS NOT NULL AND a.completes_bank
                ORDER BY a.submitted_at ASC, a.id ASC LIMIT 1) x ON true
            ORDER BY u.aid, u.user_id
            """)
    List<Object[]> progress(@Param("ids") Collection<Long> ids);

    /** max bài giao mới nhất (kể cả đã hủy) của MỖI lớp, mới trước. */
    @Query(nativeQuery = true, value = """
            SELECT a.* FROM assignments a WHERE a.id IN (
              SELECT r.id FROM (SELECT id, row_number() OVER (PARTITION BY class_id ORDER BY id DESC) AS rn
                                FROM assignments WHERE class_id IN (:classIds)) r
              WHERE r.rn <= :max)
            ORDER BY a.id DESC
            """)
    List<Assignment> latestPerClass(@Param("classIds") Collection<Long> classIds, @Param("max") int max);

    /**
     * [assignment id, số người nhận còn hiệu lực, số đã nộp] cho nhiều bài. Người nhận tính như recipientIds (danh sách riêng nếu có, không thì học viên đang học lớp).
     * Đã nộp: lượt bài thường đã nộp, phiên viết đã nộp (job chấm không lỗi hẳn), lượt nói GRADING/GRADED. Bài không người nhận không có dòng.
     */
    @Query(nativeQuery = true, value = """
            SELECT r.aid, COUNT(*), SUM(CASE WHEN
                EXISTS (SELECT 1 FROM student_exercise_attempts x WHERE x.assignment_id = r.aid AND x.user_id = r.uid AND x.submitted_at IS NOT NULL AND x.completes_bank)
                OR EXISTS (SELECT 1 FROM writing_sessions w WHERE w.assignment_id = r.aid AND w.user_id = r.uid AND w.status = 'SUBMITTED'
                    AND NOT EXISTS (SELECT 1 FROM ai_jobs j WHERE j.id = w.grade_job_id AND j.status = 'FAILED'))
                OR EXISTS (SELECT 1 FROM speaking_submissions s WHERE s.assignment_id = r.aid AND s.user_id = r.uid AND s.status IN ('GRADING', 'GRADED'))
                THEN 1 ELSE 0 END)
            FROM (SELECT a.id AS aid, t.user_id AS uid FROM assignments a
                  JOIN assignment_targets t ON t.assignment_id = a.id WHERE a.id IN (:ids)
                  UNION
                  SELECT a.id, m.user_id FROM assignments a
                  JOIN class_members m ON m.class_id = a.class_id AND m.status = 'ACTIVE'
                  WHERE a.id IN (:ids) AND NOT EXISTS (SELECT 1 FROM assignment_targets t2 WHERE t2.assignment_id = a.id)) r
            GROUP BY r.aid
            """)
    List<Object[]> recipientCounts(@Param("ids") Collection<Long> ids);

    /** [attempt id, user id, điểm máy, điểm tối đa, nộp lúc]: lượt đã nộp của bài này. */
    @Query(nativeQuery = true, value = """
            SELECT a.id, a.user_id, coalesce(a.machine_score, a.score), a.max_score, a.submitted_at FROM student_exercise_attempts a
            WHERE a.id = :attemptId AND a.assignment_id = :assignmentId AND a.submitted_at IS NOT NULL
            """)
    List<Object[]> submittedAttempt(@Param("attemptId") Long attemptId, @Param("assignmentId") Long assignmentId);

    /** result_mode của lượt (rỗng nếu không có): Nghe ép (COUNT_ONLY) không đưa điểm cho học viên. */
    @Query(nativeQuery = true, value = "SELECT a.result_mode FROM student_exercise_attempts a WHERE a.id = :attemptId")
    List<String> resultModeOf(@Param("attemptId") Long attemptId);

    /** [attempt id, nộp lúc, điểm máy, điểm tối đa] lượt đã nộp ĐẦU TIÊN của một học viên cho bài này (D-143: trạng thái nộp theo lượt đầu). */
    @Query(nativeQuery = true, value = """
            SELECT a.id, a.submitted_at, coalesce(a.machine_score, a.score), a.max_score FROM student_exercise_attempts a
            WHERE a.assignment_id = :id AND a.user_id = :userId AND a.submitted_at IS NOT NULL AND a.completes_bank ORDER BY a.submitted_at ASC, a.id ASC LIMIT 1
            """)
    List<Object[]> latestSubmitted(@Param("id") Long id, @Param("userId") Long userId);

    /** [assignment id, user id, attempt id, nộp lúc, điểm máy, điểm tối đa] mọi lượt đã nộp của các bài, cũ đến mới (D-177: bài giao có Video làm lại được). */
    @Query(nativeQuery = true, value = """
            SELECT a.assignment_id, a.user_id, a.id, a.submitted_at, coalesce(a.machine_score, a.score), a.max_score FROM student_exercise_attempts a
            WHERE a.assignment_id IN (:ids) AND a.submitted_at IS NOT NULL AND a.completes_bank ORDER BY a.submitted_at ASC, a.id ASC
            """)
    List<Object[]> submittedAttempts(@Param("ids") Collection<Long> ids);

    /** Như submittedAttempts nhưng chỉ của một học viên. */
    @Query(nativeQuery = true, value = """
            SELECT a.assignment_id, a.user_id, a.id, a.submitted_at, coalesce(a.machine_score, a.score), a.max_score FROM student_exercise_attempts a
            WHERE a.assignment_id IN (:ids) AND a.user_id = :userId AND a.submitted_at IS NOT NULL AND a.completes_bank ORDER BY a.submitted_at ASC, a.id ASC
            """)
    List<Object[]> submittedAttemptsOfUser(@Param("ids") Collection<Long> ids, @Param("userId") Long userId);

    /** Như submittedAttempts nhưng chỉ của người nhận còn hiệu lực (tính như recipientCounts). */
    @Query(nativeQuery = true, value = """
            SELECT a.assignment_id, a.user_id, a.id, a.submitted_at, coalesce(a.machine_score, a.score), a.max_score FROM student_exercise_attempts a
            WHERE a.assignment_id IN (:ids) AND a.submitted_at IS NOT NULL AND a.completes_bank AND (
                EXISTS (SELECT 1 FROM assignment_targets t WHERE t.assignment_id = a.assignment_id AND t.user_id = a.user_id)
                OR (NOT EXISTS (SELECT 1 FROM assignment_targets t2 WHERE t2.assignment_id = a.assignment_id)
                    AND EXISTS (SELECT 1 FROM class_members m JOIN assignments s ON s.class_id = m.class_id
                                WHERE s.id = a.assignment_id AND m.user_id = a.user_id AND m.status = 'ACTIVE')))
            ORDER BY a.submitted_at ASC, a.id ASC
            """)
    List<Object[]> recipientSubmittedAttempts(@Param("ids") Collection<Long> ids);
}
