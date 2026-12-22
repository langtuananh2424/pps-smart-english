package com.pps.smartenglish.ai.reflexclip;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** D-248: câu trả lời viết (bước 1) và câu đã tập nói (bước 2, bảng reflex_clip_rehearsals) của Clip phản xạ. */
public interface ReflexClipAnswerRepository extends JpaRepository<ReflexClipAnswer, Long> {

    List<ReflexClipAnswer> findByAttemptIdOrderByRoundAscIdAsc(Long attemptId);

    List<ReflexClipAnswer> findByJobId(Long jobId);

    /** Job chấm vòng lỗi hẳn: bỏ các dòng của vòng đó để học viên nộp lại (lượt đã hoàn ở AiJobFinisher). */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from ReflexClipAnswer a where a.jobId = :jobId")
    int deleteByJobId(@Param("jobId") Long jobId);

    @Query(value = "select question_id from reflex_clip_rehearsals where attempt_id = :attemptId", nativeQuery = true)
    List<Long> rehearsedQuestionIds(@Param("attemptId") Long attemptId);

    @Modifying
    @Query(value = "insert into reflex_clip_rehearsals (attempt_id, question_id) values (:attemptId, :questionId) on conflict do nothing",
            nativeQuery = true)
    int markRehearsed(@Param("attemptId") Long attemptId, @Param("questionId") Long questionId);
}
