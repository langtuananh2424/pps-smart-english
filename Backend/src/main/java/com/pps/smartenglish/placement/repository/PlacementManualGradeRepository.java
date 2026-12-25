package com.pps.smartenglish.placement.repository;

import com.pps.smartenglish.placement.domain.PlacementManualGrade;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PlacementManualGradeRepository extends JpaRepository<PlacementManualGrade, Long> {

    Optional<PlacementManualGrade> findByAttemptIdAndSkill(Long attemptId, String skill);

    List<PlacementManualGrade> findByAttemptIdIn(Collection<Long> attemptIds);
}
