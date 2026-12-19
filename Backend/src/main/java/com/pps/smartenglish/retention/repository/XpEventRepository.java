package com.pps.smartenglish.retention.repository;

import com.pps.smartenglish.retention.domain.XpEvent;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface XpEventRepository extends JpaRepository<XpEvent, Long> {

    /** XP đã nhận theo nguồn và tham chiếu (LESSON: lessonId; EXERCISE, EXERCISE_HIGH: bankId; PRONUNCIATION: id lượt luyện phát âm). */
    List<XpEvent> findByUserIdAndSourceInAndRefIdIn(Long userId, Collection<String> sources, Collection<Long> refIds);

    /** XP một lượt làm bài đã sinh ra (HV-GAME-01), theo thứ tự cộng. */
    List<XpEvent> findByUserIdAndAttemptIdOrderByIdAsc(Long userId, Long attemptId);

    /**
     * Trả 1 chỉ khi chèn được dòng mới (lần đầu cho (user, source, ref)); đồng thời thì bên thua ném lỗi trùng và rollback.
     * attemptId: lượt làm bài sinh ra XP, null với XP bài giảng.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(nativeQuery = true, value = """
            INSERT INTO xp_events (user_id, source, ref_id, xp, attempt_id)
            SELECT :userId, :source, :refId, :xp, :attemptId
            WHERE NOT EXISTS (SELECT 1 FROM xp_events WHERE user_id = :userId AND source = :source AND ref_id = :refId)
            """)
    int insertIfAbsent(@Param("userId") Long userId, @Param("source") String source, @Param("refId") Long refId,
                       @Param("xp") int xp, @Param("attemptId") Long attemptId);
}
