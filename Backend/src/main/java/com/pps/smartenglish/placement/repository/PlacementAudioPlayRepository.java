package com.pps.smartenglish.placement.repository;

import com.pps.smartenglish.placement.domain.PlacementAudioPlay;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PlacementAudioPlayRepository extends JpaRepository<PlacementAudioPlay, Long> {

    Optional<PlacementAudioPlay> findFirstByAttemptIdAndGroupIdOrderByPlayNoDesc(Long attemptId, Long groupId);
}
