package com.pps.smartenglish.placement.repository;

import com.pps.smartenglish.placement.domain.PlacementStep;
import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PlacementStepRepository extends JpaRepository<PlacementStep, Long> {

    List<PlacementStep> findByAttemptIdOrderByPositionAsc(Long attemptId);

    /** Lượt có phần đang chạy đã qua hạn trước mốc cutoff (đã trừ ân hạn). */
    @Query("select s.attemptId from PlacementStep s where s.finishedAt is null and s.deadlineAt < :cutoff order by s.id")
    List<Long> findOverdueAttemptIds(@Param("cutoff") Instant cutoff, Pageable page);
}
