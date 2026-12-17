package com.pps.smartenglish.commerce.repository;

import com.pps.smartenglish.commerce.domain.ActivationLink;
import com.pps.smartenglish.commerce.dto.ActivationLinkView;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface ActivationLinkRepository extends JpaRepository<ActivationLink, Long> {

    /** key là mẫu LIKE chữ thường đã escape bằng '!', '' = không lọc: tìm theo tên gói hoặc ghi chú. */
    String MATCHING = "(:key = '' or lower(p.name) like :key escape '!' or lower(l.note) like :key escape '!')";

    Optional<ActivationLink> findByTokenHash(String tokenHash);

    boolean existsByProductId(Long productId);

    @Query("select distinct l.productId from ActivationLink l")
    List<Long> findUsedProductIds();

    /** Không có token: danh sách admin chỉ thấy hash gián tiếp qua id. */
    @Query("select new com.pps.smartenglish.commerce.dto.ActivationLinkView(l.id, l.productId, p.name, l.maxUses, "
            + "l.usedCount, l.expiresAt, l.revokedAt, l.note, l.createdAt) "
            + "from ActivationLink l, Product p where p.id = l.productId and l.id < :before and " + MATCHING + " order by l.id desc")
    List<ActivationLinkView> findPage(@Param("before") Long before, @Param("key") String key, Pageable page);

    @Query("select count(l) from ActivationLink l, Product p where p.id = l.productId and " + MATCHING)
    long countMatching(@Param("key") String key);

    @Query("select new com.pps.smartenglish.commerce.dto.ActivationLinkView(l.id, l.productId, p.name, l.maxUses, "
            + "l.usedCount, l.expiresAt, l.revokedAt, l.note, l.createdAt) "
            + "from ActivationLink l, Product p where p.id = l.productId and l.id = :id")
    Optional<ActivationLinkView> findView(@Param("id") Long id);

    /**
     * Giữ một lượt dùng: một UPDATE có điều kiện nên nhiều người đồng thời không vượt max_uses.
     * 0 dòng = hết lượt, đã hết hạn hoặc đã thu hồi.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update ActivationLink l set l.usedCount = l.usedCount + 1, l.updatedAt = :now "
            + "where l.id = :id and l.usedCount < l.maxUses and l.revokedAt is null and l.expiresAt > :now")
    int claimUse(@Param("id") Long id, @Param("now") Instant now);

    /** Chỉ đặt lần đầu nên gọi lại không đổi thời điểm thu hồi cũ. */
    @Transactional
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update ActivationLink l set l.revokedAt = :now, l.updatedAt = :now where l.id = :id and l.revokedAt is null")
    int revoke(@Param("id") Long id, @Param("now") Instant now);
}
