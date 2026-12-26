package com.pps.smartenglish.commerce.repository;

import com.pps.smartenglish.commerce.domain.BonusGrant;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BonusGrantRepository extends JpaRepository<BonusGrant, Long> {

    Optional<BonusGrant> findByUserIdAndCourseIdAndMainCourseId(Long userId, Long courseId, Long mainCourseId);

    List<BonusGrant> findByUserIdAndMainCourseId(Long userId, Long mainCourseId);

    @Query("select distinct g.courseId from BonusGrant g where g.userId = :userId and (g.expiresAt is null or g.expiresAt > :now)")
    List<Long> activeCourseIds(@Param("userId") Long userId, @Param("now") Instant now);
}
