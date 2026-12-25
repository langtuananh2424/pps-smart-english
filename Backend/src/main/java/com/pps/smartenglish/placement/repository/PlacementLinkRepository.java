package com.pps.smartenglish.placement.repository;

import com.pps.smartenglish.placement.domain.PlacementLink;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PlacementLinkRepository extends JpaRepository<PlacementLink, Long> {

    Optional<PlacementLink> findByTokenHash(String tokenHash);

    /** Một UPDATE có điều kiện nên nhiều người đồng thời không vượt max_uses; max_uses 0 không chặn nhưng vẫn đếm. */
    @Modifying
    @Query("update PlacementLink l set l.usedCount = l.usedCount + 1, l.updatedAt = :now where l.id = :id"
            + " and (l.maxUses = 0 or l.usedCount < l.maxUses) and l.revokedAt is null and l.expiresAt > :now")
    int claimUse(@Param("id") Long id, @Param("now") Instant now);

    @Query("select distinct l.bankId from PlacementLink l")
    List<Long> findBankIds();

    /** note: mẫu LIKE escape bằng '!', '' = không lọc; bankIds: đề có tên khớp. */
    @Query("select l from PlacementLink l where :note = '' or lower(l.note) like :note escape '!' or l.bankId in :bankIds")
    Page<PlacementLink> search(@Param("note") String note, @Param("bankIds") List<Long> bankIds, Pageable page);
}
