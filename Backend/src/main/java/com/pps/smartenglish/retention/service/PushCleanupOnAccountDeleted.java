package com.pps.smartenglish.retention.service;

import com.pps.smartenglish.retention.repository.PushSubscriptionRepository;
import com.pps.smartenglish.shared.event.AccountDeleted;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/** Tài khoản đã xóa không nhận thông báo đẩy nữa: gỡ mọi thiết bị đã đăng ký (dữ liệu kỹ thuật, không phải dữ liệu học). */
@Component
class PushCleanupOnAccountDeleted {

    private final PushSubscriptionRepository subscriptions;

    PushCleanupOnAccountDeleted(PushSubscriptionRepository subscriptions) {
        this.subscriptions = subscriptions;
    }

    @EventListener
    public void onAccountDeleted(AccountDeleted e) {
        subscriptions.deleteAllOfUser(e.userId());
    }
}
