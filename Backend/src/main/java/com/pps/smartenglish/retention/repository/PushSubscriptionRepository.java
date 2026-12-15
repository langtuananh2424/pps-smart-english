package com.pps.smartenglish.retention.repository;

import com.pps.smartenglish.retention.domain.PushSubscription;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface PushSubscriptionRepository extends JpaRepository<PushSubscription, Long> {

    Optional<PushSubscription> findByEndpoint(String endpoint);

    List<PushSubscription> findByUserIdOrderByIdAsc(Long userId);

    @Query(value = """
            select s.* from push_subscriptions s
            where s.user_id in (:userIds) and s.channel = 'WEBPUSH'
              and not exists (select 1 from notification_opt_outs o
                              where o.user_id = s.user_id and o.group_key = :groupKey)
            order by s.id
            """, nativeQuery = true)
    List<PushSubscription> findEnabledWebPushTargets(@Param("userIds") List<Long> userIds, @Param("groupKey") String groupKey);

    /** Chỉ xóa của chính mình: endpoint của người khác không bị đụng tới. */
    @Transactional
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from PushSubscription s where s.endpoint = :endpoint and s.userId = :userId")
    int deleteOwned(@Param("endpoint") String endpoint, @Param("userId") Long userId);

    /** Endpoint hết hiệu lực (404/410): xóa theo id, không cần biết chủ. */
    @Transactional
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from PushSubscription s where s.id = :id")
    int deleteBySubscriptionId(@Param("id") Long id);

    /** Tài khoản đã xóa: thiết bị không còn nhận thông báo đẩy. */
    @Modifying(flushAutomatically = true)
    @Query("delete from PushSubscription s where s.userId = :userId")
    int deleteAllOfUser(@Param("userId") Long userId);
}
