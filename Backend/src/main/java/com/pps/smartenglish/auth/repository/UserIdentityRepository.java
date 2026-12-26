package com.pps.smartenglish.auth.repository;

import com.pps.smartenglish.auth.domain.UserIdentity;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserIdentityRepository extends JpaRepository<UserIdentity, Long> {

    Optional<UserIdentity> findByProviderAndProviderSubject(String provider, String providerSubject);

    /**
     * Tài khoản đã xóa: giữ dòng liên kết nhưng thêm tiền tố vào subject, để lần đăng nhập Google sau không vào lại tài khoản cũ
     * mà tạo tài khoản mới; subject gốc vẫn đọc được từ phần sau tiền tố.
     */
    @Modifying(flushAutomatically = true)
    @Query(value = "update user_identities set provider_subject = concat('deleted:', cast(user_id as varchar), ':', provider_subject), "
            + "updated_at = current_timestamp where user_id = :userId", nativeQuery = true)
    int retireAll(@Param("userId") long userId);
}
