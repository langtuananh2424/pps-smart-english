package com.pps.smartenglish.ai.repository;

import com.pps.smartenglish.ai.domain.AiQuotaLedgerEntry;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AiQuotaLedgerRepository extends JpaRepository<AiQuotaLedgerEntry, Long> {

    /** Luôn kèm userId: chỉ sổ của chính người gọi. Mới nhất trước. */
    List<AiQuotaLedgerEntry> findByUserIdAndIdLessThanOrderByIdDesc(Long userId, Long before, Pageable page);
}
