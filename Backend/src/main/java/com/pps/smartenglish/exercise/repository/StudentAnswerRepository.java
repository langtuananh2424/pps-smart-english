package com.pps.smartenglish.exercise.repository;

import com.pps.smartenglish.exercise.domain.StudentAnswer;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface StudentAnswerRepository extends JpaRepository<StudentAnswer, Long> {

    List<StudentAnswer> findByAttemptId(Long attemptId);

    Optional<StudentAnswer> findByAttemptIdAndQuestionId(Long attemptId, Long questionId);

    /** CMS: câu đã có bài nộp thì không đổi type và không bỏ lựa chọn đang có; sửa đáp án thì phải chấm lại. */
    boolean existsByQuestionId(Long questionId);

    /** D-202: nhóm có câu chọn đã có bài nộp thì không đổi được phạm vi quiz video của nhóm. */
    @Query("select count(a) > 0 from StudentAnswer a, Question q where a.questionId = q.id and q.groupId = :groupId "
            + "and q.type in ('CHOICE_ONE', 'CHOICE_MANY')")
    boolean existsChoiceAnswerInGroup(@Param("groupId") Long groupId);

    /** Trong các id đã cho, câu nào đã có bài nộp (cho regradeRequired). */
    @Query("select distinct a.questionId from StudentAnswer a where a.questionId in :ids")
    List<Long> findQuestionIdsWithAnswers(@Param("ids") Collection<Long> ids);

    /** Câu trả lời của lượt ĐÃ nộp cho một câu: số câu trả lời bị ảnh hưởng khi chấm lại. */
    @Query("select count(a) from StudentAnswer a, StudentAttempt t where a.questionId = :questionId and t.id = a.attemptId "
            + "and t.submittedAt is not null")
    long countSubmitted(@Param("questionId") Long questionId);

    /** Số lượt làm bài (đã nộp) bị ảnh hưởng. */
    @Query("select count(distinct a.attemptId) from StudentAnswer a, StudentAttempt t where a.questionId = :questionId "
            + "and t.id = a.attemptId and t.submittedAt is not null")
    long countSubmittedAttempts(@Param("questionId") Long questionId);

    /**
     * Cận trên số lời gọi AI khi chấm lại câu viết lại: câu trả lời có text khác rỗng. Ép json về chuỗi để đếm giống nhau
     * trên H2 và PostgreSQL (jsonb in dấu cách sau ':'). Cận trên vì luật còn quyết được nhiều câu mà không cần AI.
     */
    @Query(value = "select count(*) from student_answers a join student_exercise_attempts t on t.id = a.attempt_id "
            + "where a.question_id = :questionId and t.submitted_at is not null and a.answer is not null "
            + "and cast(a.answer as varchar(100000)) not like '%\"text\":\"\"%' "
            + "and cast(a.answer as varchar(100000)) not like '%\"text\": \"\"%'", nativeQuery = true)
    long countWithText(@Param("questionId") Long questionId);

    /** Ghi kết quả chấm lại: đổi is_correct sang bất kỳ giá trị nào, kể cả đang null. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update StudentAnswer a set a.correct = :correct, a.credit = :credit, "
            + "a.answerVersion = (select q.answerVersion from Question q where q.id = a.questionId) where a.id = :id")
    int setVerdict(@Param("id") Long id, @Param("correct") boolean correct, @Param("credit") BigDecimal credit);

    /** Ghi kết quả AI một lần: chỉ khi còn null nên chạy lại cùng job không ghi đè hay tính điểm hai lần. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update StudentAnswer a set a.correct = :correct, a.credit = :credit where a.attemptId = :attemptId "
            + "and a.questionId = :questionId and a.correct is null")
    int applyAiVerdict(@Param("attemptId") Long attemptId, @Param("questionId") Long questionId, @Param("correct") boolean correct,
                       @Param("credit") BigDecimal credit);

    /** Ghi điểm câu Viết/Nói một lần: chỉ khi credit còn null nên kết quả đến trùng không cộng hai lần (D-145). */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update StudentAnswer a set a.credit = :credit where a.attemptId = :attemptId and a.questionId = :questionId "
            + "and a.credit is null")
    int applyAiCredit(@Param("attemptId") Long attemptId, @Param("questionId") Long questionId, @Param("credit") BigDecimal credit);

    /** D-147: câu Viết/Nói không chấm được: credit 0 kèm lý do, cũng chỉ một lần (chỉ khi credit còn null). */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update StudentAnswer a set a.credit = 0, a.aiFailReason = :reason, a.aiFailRefunded = :refunded where a.attemptId = :attemptId "
            + "and a.questionId = :questionId and a.credit is null")
    int applyAiFailure(@Param("attemptId") Long attemptId, @Param("questionId") Long questionId, @Param("reason") String reason,
                       @Param("refunded") boolean refunded);

    /** Câu viết lại của lượt chưa có kết quả (job AI lỗi hẳn hoặc hết lượt lúc nộp): sai, credit 0 kèm lý do; chỉ câu còn null. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update StudentAnswer a set a.correct = false, a.credit = 0, a.aiFailReason = :reason, a.aiFailRefunded = :refunded "
            + "where a.attemptId = :attemptId and a.correct is null and a.questionId in (select q.id from Question q where q.type in :types)")
    int applyAiRewriteFailure(@Param("attemptId") Long attemptId, @Param("reason") String reason, @Param("refunded") boolean refunded,
                              @Param("types") java.util.Collection<String> types);

    /** D-62: [đã nộp, đúng] theo (khóa, dạng) trong bộ PRACTICE của khóa. */
    @Query("""
            select new com.pps.smartenglish.exercise.api.TypeCount(lv.courseId, q.type, q.variant, count(a), count(case when a.correct = true then 1 end))
            from StudentAnswer a, StudentAttempt t, Question q, QuestionBank b, Topic tp, CourseLevel lv
            where t.id = a.attemptId and t.userId = :userId and t.submittedAt is not null and q.id = a.questionId
              and b.id = q.bankId and b.mode = 'PRACTICE' and b.purpose = 'COURSE' and tp.id = b.topicId
              and lv.id = tp.levelId and lv.courseId in :courseIds
            group by lv.courseId, q.type, q.variant
            """)
    List<com.pps.smartenglish.exercise.api.TypeCount> typeCounts(@Param("userId") Long userId, @Param("courseIds") java.util.Collection<Long> courseIds);
}
