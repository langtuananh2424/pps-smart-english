package com.pps.smartenglish.commerce.repository;

import com.pps.smartenglish.commerce.domain.ActivationRedemption;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ActivationRedemptionRepository extends JpaRepository<ActivationRedemption, Long> {

    /** [id, userId, email, displayName, redeemedAt] mới nhất trước, phân trang theo id (con trỏ). */
    @Query(value = """
            select r.id, r.user_id, COALESCE(u.email, u.username), p.display_name, r.redeemed_at from activation_redemptions r
            join users u on u.id = r.user_id left join user_profiles p on p.user_id = r.user_id
            where r.link_id = :linkId and r.id < :before order by r.id desc limit :limit""", nativeQuery = true)
    List<Object[]> findPage(@Param("linkId") long linkId, @Param("before") long before, @Param("limit") int limit);
}
