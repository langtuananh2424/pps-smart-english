package com.pps.smartenglish.placement.repository;

import com.pps.smartenglish.placement.domain.PlacementConfig;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface PlacementConfigRepository extends JpaRepository<PlacementConfig, Integer> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from PlacementConfig c where c.id = 1")
    Optional<PlacementConfig> lockCurrent();
}
