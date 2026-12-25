package com.pps.smartenglish.placement.repository;

import com.pps.smartenglish.placement.domain.PlacementAttempt;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PlacementAttemptRepository extends JpaRepository<PlacementAttempt, Long> {

    /** Khóa dòng để nộp/lưu nháp của cùng một lượt chạy tuần tự. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from PlacementAttempt a where a.id = :id")
    Optional<PlacementAttempt> lockById(@Param("id") Long id);

    /** Khóa dòng user để start song song của cùng một người không vượt số lượt. */
    @Query(value = "select id from users where id = :userId for update", nativeQuery = true)
    List<Long> lockUser(@Param("userId") Long userId);

    /** Lượt dở của đường mặc định và của link không lẫn nhau; số lần làm lại chỉ đếm lượt không qua link (D-262). */
    Optional<PlacementAttempt> findFirstByUserIdAndBankIdAndLinkIdIsNullAndSubmittedAtIsNullOrderByIdDesc(Long userId, Long bankId);

    Optional<PlacementAttempt> findFirstByUserIdAndLinkIdAndSubmittedAtIsNullOrderByIdDesc(Long userId, Long linkId);

    long countByUserIdAndBankIdAndLinkIdIsNullAndSubmittedAtIsNotNull(Long userId, Long bankId);

    /** Lượt qua link mới nhất chưa xong (cùng điều kiện DONE của PlacementStage). */
    @Query("select a.id from PlacementAttempt a where a.userId = :userId and a.linkId is not null"
            + " and (a.submittedAt is null or (a.writingTimeLimitSec is not null and a.overallBand is null)) order by a.id desc")
    List<Long> findUnfinishedLinkIds(@Param("userId") Long userId, Pageable page);

    @Query("select a.id from PlacementAttempt a where a.examCode = :code")
    Optional<Long> findIdByExamCode(@Param("code") String code);

    boolean existsByExamCode(String examCode);

    long countBySessionId(Long sessionId);

    @Query("select a.sessionId, count(a) from PlacementAttempt a where a.sessionId in :ids group by a.sessionId")
    List<Object[]> countBySessionIds(@Param("ids") List<Long> ids);

    @Query("select a.id from PlacementAttempt a where a.writingStartedAt is not null and a.writingSubmittedAt is null"
            + " and a.writingDeadlineAt < :cutoff order by a.id")
    List<Long> findOverdueWritingIds(@Param("cutoff") Instant cutoff, Pageable page);

    Optional<PlacementAttempt> findFirstByUserIdAndSubmittedAtIsNotNullAndOverallBandIsNotNullOrderBySubmittedAtDescIdDesc(Long userId);

    @Query("""
            select a from PlacementAttempt a
            where a.userId = :userId and a.submittedAt is not null and not exists (
                select 1 from PlacementAttempt newer
                where newer.userId = a.userId and newer.bankId = a.bankId
                  and (newer.submittedAt > a.submittedAt or (newer.submittedAt = a.submittedAt and newer.id > a.id))
            ) order by a.submittedAt desc, a.id desc
            """)
    List<PlacementAttempt> findLatestSubmittedByBank(@Param("userId") Long userId);

    /** Lượt chưa nộp mà deadline đã qua trước mốc cutoff (đã trừ ân hạn); lấy theo lô để job không nạp quá nhiều. */
    @Query("select a.id from PlacementAttempt a where a.submittedAt is null and a.deadlineAt < :cutoff order by a.id")
    List<Long> findOverdueIds(@Param("cutoff") Instant cutoff, Pageable page);

    /** Không có câu trả lời ở cả nháp lẫn bài nộp, chưa giữ ca, chưa viết (D-262). */
    String NO_ANSWERS = " session_id is null and writing_started_at is null and (case when jsonb_typeof(draft_answers) = 'array' then jsonb_array_length(draft_answers) else 0 end) = 0"
            + " and (case when jsonb_typeof(answers) = 'array' then jsonb_array_length(answers) else 0 end) = 0";

    /** Lượt trống của khách bắt đầu trước mốc cutoff, kể cả đã tự nộp. */
    @Query(value = "select id from placement_attempts where user_id is null and started_at < :cutoff and" + NO_ANSWERS
            + " order by id limit :size", nativeQuery = true)
    List<Long> findGuestEmptyIds(@Param("cutoff") Instant cutoff, @Param("size") int size);

    /** Xóa kèm lại điều kiện: nháp vừa được lưu giữa lúc chọn và xóa thì giữ nguyên. Điểm chấm tay chỉ có ở lượt đã viết. */
    @Modifying
    @Query(value = "delete from placement_attempts where id in (:ids) and user_id is null and" + NO_ANSWERS, nativeQuery = true)
    int deleteGuestEmpty(@Param("ids") List<Long> ids);
}
