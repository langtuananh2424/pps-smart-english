package com.pps.smartenglish.exercise.repository;

import com.pps.smartenglish.exercise.domain.StudentAttempt;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface StudentAttemptRepository extends JpaRepository<StudentAttempt, Long> {

    /** D-187: lượt mới nhất có khóa (đề luyện tập) của người này trên bộ; dùng để trừ lượt AI đúng khóa. */
    Optional<StudentAttempt> findFirstByUserIdAndBankIdAndCourseIdIsNotNullOrderByIdDesc(Long userId, Long bankId);

    /** Khóa dòng lượt đến hết transaction: nộp bài và nhận điểm AI muộn tuần tự với nhau (D-145). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from StudentAttempt a where a.id = :id")
    Optional<StudentAttempt> lockById(@Param("id") Long id);

    /** Khóa dòng lượt (đã nộp hay chưa) đến hết transaction, không nạp entity. */
    @Query(value = "select id from student_exercise_attempts where id = :id for update", nativeQuery = true)
    List<Long> lockRow(@Param("id") Long id);

    /** Khóa dòng lượt nếu còn mở; rỗng = đã nộp hoặc không có. Đọc scalar nên không dính bản đã cache trong transaction. */
    @Query(value = "select id from student_exercise_attempts where id = :id and submitted_at is null for update", nativeQuery = true)
    List<Long> lockIfOpen(@Param("id") Long id);

    /** Luôn kèm userId: attempt của người khác coi như không tồn tại. */
    Optional<StudentAttempt> findByIdAndUserId(Long id, Long userId);

    /** D-153: lượt của bài giao đã hủy bị đóng băng, không tính là lượt mở. Dùng chung cho mọi truy vấn lượt mở. */
    String LIVE = "(a.assignmentId is null or exists (select 1 from Assignment s where s.id = a.assignmentId and s.status = 'ACTIVE'))";

    /** bankId null = mọi bộ; openOnly = chỉ lượt chưa nộp (và không thuộc bài đã hủy). */
    @Query("select a from StudentAttempt a where a.userId = :userId and a.id < :before "
            + "and (:bankId is null or a.bankId = :bankId) and (:openOnly = false or (a.submittedAt is null and " + LIVE + ")) order by a.id desc")
    List<StudentAttempt> findPage(@Param("userId") Long userId, @Param("before") Long before,
                                  @Param("bankId") Long bankId, @Param("openOnly") boolean openOnly, Pageable page);

    /** D-63, D-203: lượt đã nộp gần nhất (đầy đủ kết quả) có bảng band riêng hoặc đủ điều kiện dùng bảng Viết mặc định. */
    @Query("select a from StudentAttempt a where a.userId = :userId and a.submittedAt is not null and a.resultMode = 'FULL' "
            + "and (exists (select 1 from ExamBandRule r where r.bankId = a.bankId) "
            + "or exists (select 1 from QuestionBank b where b.id = a.bankId and b.mode = 'EXAM' and b.purpose <> 'PLACEMENT' "
            + "and exists (select 1 from Question q where q.bankId = b.id and q.type = 'WRITING' and q.archivedAt is null))) "
            + "order by a.submittedAt desc, a.id desc")
    List<StudentAttempt> findLatestBanded(@Param("userId") Long userId, Pageable page);

    /** Nộp bài nguyên tử: chỉ một trong các request đồng thời thấy submitted_at IS NULL; 0 dòng = đã nộp rồi. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update StudentAttempt a set a.submittedAt = :now, a.score = :score, a.maxScore = :maxScore "
            + "where a.id = :id and a.submittedAt is null")
    int claimSubmission(@Param("id") Long id, @Param("now") Instant now, @Param("score") BigDecimal score,
                        @Param("maxScore") int maxScore);

    /**
     * Tính lại điểm lượt đã nộp bằng tổng credit các câu (bỏ qua câu chưa chấm), nguyên tử và idempotent: dùng sau khi AI chấm
     * xong và sau khi chấm lại, không cộng dồn delta nên không trôi làm tròn.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update StudentAttempt a set "
            + "a.machineScore = case when a.machineScore is null then null "
            + "else (select coalesce(sum(s.credit), 0) from StudentAnswer s where s.attemptId = a.id) end, "
            + "a.score = coalesce((select o.score from GradeOverride o where o.id = "
            + "(select max(x.id) from GradeOverride x where x.attemptId = a.id and x.score is not null)), "
            + "(select coalesce(sum(s.credit), 0) from StudentAnswer s where s.attemptId = a.id)) "
            + "where a.id = :id and a.submittedAt is not null")
    int recomputeScore(@Param("id") Long id);

    /**
     * D-224: lượt theo part vừa nộp đủ mọi part còn câu của bộ (cùng điều kiện với ForcedPass.allDone: xét part, không xét từng câu; trong cùng phạm vi tự học hoặc bài giao, qua các lượt COUNT_ONLY đã nộp
     * gồm cả lượt này) thì đánh dấu là lượt hoàn thành bài. 0 dòng = chưa đủ hoặc không phải lượt theo part.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(nativeQuery = true, value = """
            UPDATE student_exercise_attempts a SET completes_bank = true
            WHERE a.id = :id AND a.part_retry AND NOT a.completes_bank AND a.submitted_at IS NOT NULL AND NOT EXISTS (
              SELECT 1 FROM questions q LEFT JOIN question_groups g ON g.id = q.group_id
              WHERE q.bank_id = a.bank_id AND q.archived_at IS NULL AND NOT EXISTS (
                SELECT 1 FROM student_exercise_attempts t WHERE t.user_id = a.user_id AND t.bank_id = a.bank_id
                  AND t.assignment_id IS NOT DISTINCT FROM a.assignment_id AND t.submitted_at IS NOT NULL AND t.result_mode = 'COUNT_ONLY'
                  AND (NOT t.part_retry OR EXISTS (SELECT 1 FROM attempt_questions aq JOIN questions q2 ON q2.id = aq.question_id
                    JOIN question_groups g2 ON g2.id = q2.group_id
                    WHERE aq.attempt_id = t.id AND coalesce(g2.part_id, g2.id) = coalesce(g.part_id, g.id)))))
            """)
    int markBankCompleted(@Param("id") Long id);

    /** D-166: điểm giáo viên sửa thành điểm của lượt; lần sửa đầu giữ điểm máy chấm vào machine_score. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = "update student_exercise_attempts set machine_score = coalesce(machine_score, score), score = :score "
            + "where id = :id and submitted_at is not null", nativeQuery = true)
    int applyTeacherScore(@Param("id") Long id, @Param("score") java.math.BigDecimal score);

    /** Lượt có giờ đang chạy (chưa tạm dừng, chưa nộp): ứng viên của AttemptTimeoutJob. */
    @Query("select a from StudentAttempt a where a.submittedAt is null and a.timeLimitSec is not null and a.resumedAt is not null "
            + "and a.id > :after order by a.id")
    List<StudentAttempt> findRunningTimed(@Param("after") long after, Pageable page);

    /** D-165: số lần thi khóa chỉ tính lượt tự vào; lượt của bài giao (assignment_id) không tính. */
    long countByUserIdAndBankIdAndAssignmentIdIsNull(Long userId, Long bankId);

    /** Bài được giao (FR-ASG-02): lượt đang làm dở, và đã nộp chưa. */
    Optional<StudentAttempt> findFirstByAssignmentIdAndUserIdAndSubmittedAtIsNullOrderByIdDesc(Long assignmentId, Long userId);

    boolean existsByAssignmentIdAndUserIdAndSubmittedAtIsNotNull(Long assignmentId, Long userId);

    /** Lượt đang làm dở (chưa nộp) mới nhất của người dùng, mọi bộ. */
    @Query("select a from StudentAttempt a where a.userId = :userId and a.submittedAt is null and " + LIVE + " order by a.id desc")
    List<StudentAttempt> openOfUser(@Param("userId") Long userId, Pageable page);

    default Optional<StudentAttempt> findFirstByUserIdAndSubmittedAtIsNullOrderByIdDesc(Long userId) {
        return openOfUser(userId, Pageable.ofSize(1)).stream().findFirst();
    }

    /** [bankId, lần nộp gần nhất] của các bộ người dùng đã nộp. */
    @Query("select a.bankId, max(a.submittedAt) from StudentAttempt a where a.userId = :userId and a.bankId in :bankIds "
            + "and a.submittedAt is not null and a.completesBank = true group by a.bankId")
    List<Object[]> lastSubmitted(@Param("userId") Long userId, @Param("bankIds") java.util.Collection<Long> bankIds);

    /** Lượt đang làm dở (chưa nộp) mới nhất của bài thi. */
    @Query("select a from StudentAttempt a where a.userId = :userId and a.bankId = :bankId and a.submittedAt is null and " + LIVE + " order by a.id desc")
    List<StudentAttempt> openOfBank(@Param("userId") Long userId, @Param("bankId") Long bankId, Pageable page);

    default Optional<StudentAttempt> findFirstByUserIdAndBankIdAndSubmittedAtIsNullOrderByIdDesc(Long userId, Long bankId) {
        return openOfBank(userId, bankId, Pageable.ofSize(1)).stream().findFirst();
    }

    Optional<StudentAttempt> findFirstByUserIdAndBankIdAndSubmittedAtIsNotNullOrderBySubmittedAtDesc(Long userId, Long bankId);

    /** Khóa dòng user để hai request start song song của cùng một người chạy tuần tự (đếm lượt thi không bị vượt). */
    @Query(value = "select id from users where id = :userId for update", nativeQuery = true)
    List<Long> lockUser(@Param("userId") Long userId);

    @Query("select coalesce(a.score, 0) from StudentAttempt a where a.id = :id")
    BigDecimal scoreOf(@Param("id") Long id);

    /** [courseId, lần làm gần nhất]. */
    @Query("""
            select lv.courseId, max(coalesce(a.submittedAt, a.startedAt))
            from StudentAttempt a, QuestionBank b, Topic t, CourseLevel lv
            where a.userId = :userId and b.id = a.bankId and t.id = b.topicId and lv.id = t.levelId
              and lv.courseId in :courseIds
            group by lv.courseId
            """)
    List<Object[]> lastActivityByCourse(@Param("userId") Long userId, @Param("courseIds") java.util.Collection<Long> courseIds);

    /** Trong questionIds, những câu thuộc bộ mà người này đang có lượt mở (cùng điều kiện openOfBank). */
    @Query("select distinct q.id from Question q, StudentAttempt a where a.bankId = q.bankId and q.id in :questionIds "
            + "and a.userId = :userId and a.submittedAt is null and " + LIVE)
    List<Long> questionsInOpenBankAttempts(@Param("userId") long userId, @Param("questionIds") java.util.Collection<Long> questionIds);
}
