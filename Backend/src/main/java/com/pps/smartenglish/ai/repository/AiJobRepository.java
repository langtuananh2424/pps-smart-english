package com.pps.smartenglish.ai.repository;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.ai.domain.AiJob;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface AiJobRepository extends JpaRepository<AiJob, Long> {

    Optional<AiJob> findByIdAndUserId(Long id, Long userId);

    /** Hàng đợi của học viên: không tính job chấm lại bài cũ (Admin yêu cầu), để học viên không bị 503 vì việc của Admin. */
    long countByStatusAndRegradeItemIdIsNullAndKindIn(String status, java.util.Collection<String> kinds);

    /** Job chấm lại đang chạy hoặc chờ: giới hạn app.regrade.max-ai-pending dựa trên số này. */
    @Query("select count(j) from AiJob j where j.regradeItemId is not null and j.status in ('PENDING', 'RUNNING')")
    long countRegradeInFlight();

    /** Job chấm lần đầu chưa xong của một lượt làm bài (cho pendingJobs); không gồm job chấm lại. */
    @Query("select j.id from AiJob j where j.attemptId = :attemptId and j.regradeItemId is null "
            + "and j.status in ('PENDING', 'RUNNING') order by j.id")
    List<Long> findPendingIdsByAttempt(@Param("attemptId") Long attemptId);

    /** Trong attemptIds, những lượt còn job chấm lần đầu chưa xong (cùng điều kiện findPendingIdsByAttempt). */
    @Query("select distinct j.attemptId from AiJob j where j.attemptId in :attemptIds and j.regradeItemId is null "
            + "and j.status in ('PENDING', 'RUNNING')")
    List<Long> findAttemptIdsWithPending(@Param("attemptIds") java.util.Collection<Long> attemptIds);

    /** D-198: job engine chấm từng câu của bộ phản xạ chưa xong; job chấm bộ phải chờ số này về 0. */
    @Query("select count(j) from AiJob j where j.attemptId = :attemptId and j.kind = 'SPEAKING_GRADE' and j.status in ('PENDING', 'RUNNING')")
    long countSpeakingInFlight(@Param("attemptId") Long attemptId);

    /** Job chấm bộ của lượt đã kết thúc (DONE/FAILED): kết quả engine đến sau đó phải tự chốt điểm câu (không còn ai chờ). RUNNING chưa tính: job bộ còn gom câu. */
    @Query("select count(j) from AiJob j where j.attemptId = :attemptId and j.kind in ('REFLEX_SET_GRADE', 'REFLEX_CLIP_SPEAK_GRADE') and j.status in ('DONE', 'FAILED')")
    long countReflexSetEnded(@Param("attemptId") Long attemptId);

    /** Hoãn job chưa làm được việc (chờ job khác): về PENDING, trả lại lượt thử đã tính ở markRunning để chờ không làm cạn số lần thử. */
    @Transactional
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update AiJob j set j.status = 'PENDING', j.attempts = j.attempts - 1, j.runAfter = :runAfter, j.lockedUntil = null, "
            + "j.updatedAt = :now where j.id = :id and j.status = 'RUNNING' and j.attempts = :attempts")
    int markDefer(@Param("id") Long id, @Param("attempts") int attempts, @Param("runAfter") Instant runAfter, @Param("now") Instant now);

    /** [id, status] của các job, để hòa giải item chấm lại đang chờ AI. */
    @Query("select j.id, j.status from AiJob j where j.id in :ids")
    List<Object[]> findStatuses(@Param("ids") java.util.Collection<Long> ids);

    /** Session đang chờ AI: không cho gửi thêm bước nào cho tới khi job xong. */
    @Query("select count(j) > 0 from AiJob j where j.sessionId = :sessionId and j.status in ('PENDING', 'RUNNING') "
            + "and j.kind in ('SCAFFOLD_FOLLOWUP', 'SCAFFOLD_DRAFT')")
    boolean existsScaffoldInFlight(@Param("sessionId") Long sessionId);

    /** Id job Scaffolding đang chạy của session (tối đa một, do requireIdle). */
    @Query("select j.id from AiJob j where j.sessionId = :sessionId and j.status in ('PENDING', 'RUNNING') "
            + "and j.kind in ('SCAFFOLD_FOLLOWUP', 'SCAFFOLD_DRAFT') order by j.id desc")
    List<Long> findScaffoldInFlightIds(@Param("sessionId") Long sessionId);

    /**
     * Khóa các job đến hạn mà không chờ worker khác (SKIP LOCKED). Gồm cả job RUNNING quá locked_until
     * (worker trước chết giữa chừng): giao hàng "ít nhất một lần".
     */
    @Query(value = "select id from ai_jobs where (status = 'PENDING' and run_after <= :now) "
            + "or (status = 'RUNNING' and locked_until < :now) order by run_after, id limit :limit for update skip locked",
            nativeQuery = true)
    List<Long> lockDue(@Param("now") Instant now, @Param("limit") int limit);

    @Transactional
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update AiJob j set j.status = 'RUNNING', j.attempts = j.attempts + 1, j.lockedUntil = :until, j.updatedAt = :now "
            + "where j.id = :id")
    int markRunning(@Param("id") Long id, @Param("until") Instant until, @Param("now") Instant now);

    /** Mọi ghi kết quả đều kèm attempts: worker cũ (lease đã bị lấy lại) ghi muộn thì 0 dòng và bị bỏ qua. */
    @Transactional
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update AiJob j set j.status = 'DONE', j.output = :output, j.error = null, j.lockedUntil = null, j.updatedAt = :now "
            + "where j.id = :id and j.status = 'RUNNING' and j.attempts = :attempts")
    int markDone(@Param("id") Long id, @Param("attempts") int attempts, @Param("output") JsonNode output,
                 @Param("now") Instant now);

    @Transactional
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update AiJob j set j.status = 'PENDING', j.runAfter = :runAfter, j.error = :error, j.lockedUntil = null, "
            + "j.updatedAt = :now where j.id = :id and j.status = 'RUNNING' and j.attempts = :attempts")
    int markRetry(@Param("id") Long id, @Param("attempts") int attempts, @Param("runAfter") Instant runAfter,
                  @Param("error") String error, @Param("now") Instant now);

    /** D-147: chấm lỗi hẳn thì làm lại từ đầu đúng một lần (attempts về 0, chạy ngay). 0 dòng = lease đã bị lấy lại. */
    @Transactional
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update AiJob j set j.status = 'PENDING', j.attempts = 0, j.autoRetried = true, j.runAfter = :now, j.error = :error, "
            + "j.lockedUntil = null, j.updatedAt = :now where j.id = :id and j.status = 'RUNNING' and j.attempts = :attempts")
    int markAutoRetry(@Param("id") Long id, @Param("attempts") int attempts, @Param("error") String error, @Param("now") Instant now);

    @Transactional
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update AiJob j set j.status = 'FAILED', j.error = :error, j.lockedUntil = null, j.updatedAt = :now "
            + "where j.id = :id and j.status = 'RUNNING' and j.attempts = :attempts")
    int markFailed(@Param("id") Long id, @Param("attempts") int attempts, @Param("error") String error,
                   @Param("now") Instant now);

    /** Ghi nguồn lượt đã trừ cho job vừa tạo trong cùng transaction. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update AiJob j set j.courseId = :courseId, j.periodStart = :start, j.chargedPeriodic = :periodic, "
            + "j.chargedPool = :pool where j.id = :id")
    int recordCharge(@Param("id") Long id, @Param("courseId") Long courseId, @Param("start") java.time.LocalDate start,
                     @Param("periodic") int periodic, @Param("pool") int pool);
}
