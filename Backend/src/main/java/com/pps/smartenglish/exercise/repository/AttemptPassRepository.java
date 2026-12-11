package com.pps.smartenglish.exercise.repository;

import com.pps.smartenglish.exercise.domain.StudentAttempt;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Dữ liệu để tính lượt đạt của nhiều lượt đã nộp trong một truy vấn (D-177), không đọc từng lượt. */
public interface AttemptPassRepository extends JpaRepository<StudentAttempt, Long> {

    /**
     * [attempt id, bank id, điểm, điểm tối đa, bộ có câu Video từ nối, mọi nhóm Video từ nối của lượt đã đạt, còn câu AI chưa có điểm].
     * Cùng điều kiện với VideoProgressRepository.passedAttempts và ResultAssembler.awaitsAi.
     */
    @Query(nativeQuery = true, value = """
            SELECT a.id, a.bank_id, a.score, a.max_score,
              EXISTS (SELECT 1 FROM questions q JOIN question_groups vg ON vg.id = q.group_id
                  WHERE q.bank_id = a.bank_id AND q.type IN ('CHOICE_ONE', 'CHOICE_MANY')
                    AND (vg.video_asset_id IS NOT NULL OR vg.video_youtube_id IS NOT NULL) AND q.archived_at IS NULL),
              NOT EXISTS (SELECT 1 FROM questions q JOIN question_groups vg ON vg.id = q.group_id
                  WHERE q.bank_id = a.bank_id AND q.type IN ('CHOICE_ONE', 'CHOICE_MANY')
                    AND (vg.video_asset_id IS NOT NULL OR vg.video_youtube_id IS NOT NULL) AND q.archived_at IS NULL
                          AND NOT EXISTS (SELECT 1 FROM attempt_video_groups v WHERE v.attempt_id = a.id AND v.group_id = q.group_id AND v.passed)),
              EXISTS (SELECT 1 FROM student_answers s JOIN questions q ON q.id = s.question_id
                      WHERE s.attempt_id = a.id AND ((q.type IN (:aiTypes) AND s.credit IS NULL) OR (q.type IN (:rewriteTypes) AND s.is_correct IS NULL)))
            FROM student_exercise_attempts a WHERE a.id IN (:ids) AND a.submitted_at IS NOT NULL
            """)
    List<Object[]> passInputs(@Param("ids") Collection<Long> ids, @Param("aiTypes") Collection<String> aiTypes,
                              @Param("rewriteTypes") Collection<String> rewriteTypes);

    /** Bộ trong danh sách có câu Video từ nối hoặc Video phản xạ còn hiệu lực (bài giao của bộ này chỉ xong khi có lượt đạt). */
    @Query(nativeQuery = true, value = """
            SELECT DISTINCT q.bank_id FROM questions q LEFT JOIN question_groups vg ON vg.id = q.group_id
            WHERE q.bank_id IN (:bankIds) AND q.archived_at IS NULL
              AND ((q.type = 'SPEAKING' AND q.variant IN (:reflexVariants)) OR (q.type IN ('CHOICE_ONE', 'CHOICE_MANY')
                   AND (vg.video_asset_id IS NOT NULL OR vg.video_youtube_id IS NOT NULL)))
            """)
    List<Long> trackedBankIds(@Param("bankIds") Collection<Long> bankIds, @Param("reflexVariants") Collection<String> reflexVariants);
}
