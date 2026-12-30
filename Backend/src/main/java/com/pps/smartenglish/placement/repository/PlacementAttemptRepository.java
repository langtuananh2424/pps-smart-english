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

    /** Lượt qua link mới nhất chưa xong: chưa làm hết các phần, hoặc còn phần chờ chấm (khớp PlacementStage). */
    @Query("select a.id from PlacementAttempt a where a.userId = :userId and a.linkId is not null"
            + " and (a.submittedAt is null or (a.stepped = true and exists (select s.id from PlacementStep s where s.attemptId = a.id"
            + " and s.skill in ('WRITING', 'SPEAKING') and not exists (select g.id from PlacementManualGrade g"
            + " where g.attemptId = a.id and g.skill = s.skill and g.gradedAt is not null)))) order by a.id desc")
    List<Long> findUnfinishedLinkIds(@Param("userId") Long userId, Pageable page);

    @Query("select a.id from PlacementAttempt a where a.examCode = :code")
    Optional<Long> findIdByExamCode(@Param("code") String code);

    boolean existsByExamCode(String examCode);

    Optional<PlacementAttempt> findFirstByUserIdAndSubmittedAtIsNotNullAndOverallBandIsNotNullOrderBySubmittedAtDescIdDesc(Long userId);

    /** Lượt thiếu kỹ năng không che lượt đủ của cùng đề (D-269): mỗi loại lấy lượt mới nhất. */
    @Query("""
            select a from PlacementAttempt a
            where a.userId = :userId and a.submittedAt is not null and not exists (
                select 1 from PlacementAttempt newer
                where newer.userId = a.userId and newer.bankId = a.bankId and newer.partial = a.partial
                  and (newer.submittedAt > a.submittedAt or (newer.submittedAt = a.submittedAt and newer.id > a.id))
            ) order by a.submittedAt desc, a.id desc
            """)
    List<PlacementAttempt> findLatestSubmittedByBank(@Param("userId") Long userId);

    /** Lượt một đồng hồ chưa nộp mà deadline đã qua trước mốc cutoff (đã trừ ân hạn); lấy theo lô để job không nạp quá nhiều. */
    @Query("select a.id from PlacementAttempt a where a.stepped = false and a.submittedAt is null and a.deadlineAt < :cutoff"
            + " order by a.id")
    List<Long> findOverdueIds(@Param("cutoff") Instant cutoff, Pageable page);

    /** Không có câu trả lời ở phần nào, chưa xong phần Nói, chưa có điểm chấm tay (D-262, D-263). */
    String NO_ANSWERS = " (case when jsonb_typeof(draft_answers) = 'array' then jsonb_array_length(draft_answers) else 0 end) = 0"
            + " and (case when jsonb_typeof(answers) = 'array' then jsonb_array_length(answers) else 0 end) = 0"
            + " and not exists (select 1 from placement_steps s where s.attempt_id = placement_attempts.id"
            + " and ((case when jsonb_typeof(s.draft) = 'array' then jsonb_array_length(s.draft) else 0 end) > 0"
            + " or (case when jsonb_typeof(s.answers) = 'array' then jsonb_array_length(s.answers) else 0 end) > 0"
            + " or (s.skill = 'SPEAKING' and s.finished_at is not null)))"
            + " and not exists (select 1 from placement_manual_grades g where g.attempt_id = placement_attempts.id and g.graded_at is not null)";

    /** Lượt trống của khách bắt đầu trước mốc cutoff. Khóa dòng để nháp không chen vào giữa lúc chọn và xóa. */
    @Query(value = "select id from placement_attempts where user_id is null and started_at < :cutoff and" + NO_ANSWERS
            + " order by id limit :size for update", nativeQuery = true)
    List<Long> findGuestEmptyIds(@Param("cutoff") Instant cutoff, @Param("size") int size);

    /** Câu xóa đọc lại điều kiện: nháp lưu ngay trước khi khóa được dòng thì giữ lượt. */
    @Modifying
    @Query(value = "delete from placement_attempts where id in (:ids) and user_id is null and" + NO_ANSWERS, nativeQuery = true)
    int deleteGuestEmpty(@Param("ids") List<Long> ids);
}
