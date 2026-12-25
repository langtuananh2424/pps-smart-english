package com.pps.smartenglish.placement.repository;

import com.pps.smartenglish.placement.domain.PlacementSession;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PlacementSessionRepository extends JpaRepository<PlacementSession, Long> {

    /** Chọn chỗ và đổi số chỗ cùng khóa dòng ca nên không vượt sức chứa. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from PlacementSession s where s.id = :id")
    Optional<PlacementSession> lockById(@Param("id") Long id);

    /** Ca còn chọn được và còn chỗ, sớm trước. */
    @Query("select s from PlacementSession s where s.status = 'OPEN' and s.entryUntil >= :now"
            + " and s.capacity > (select count(a) from PlacementAttempt a where a.sessionId = s.id) order by s.startsAt, s.id")
    List<PlacementSession> findAvailable(@Param("now") Instant now, Pageable page);

    Page<PlacementSession> findByEntryUntilGreaterThanEqualOrderByStartsAtAscIdAsc(Instant now, Pageable page);

    Page<PlacementSession> findByEntryUntilLessThanOrderByStartsAtDescIdDesc(Instant now, Pageable page);
}
