package com.pps.smartenglish.commerce.service;

import com.pps.smartenglish.auth.repository.UserRepository;
import com.pps.smartenglish.shared.error.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/** Chỉ kích hoạt link yêu cầu email đã xác thực (FR-COM-04, D-189); mua hàng và làm bài không chặn. */
@Component
public class EmailVerification {

    private final UserRepository users;

    EmailVerification(UserRepository users) {
        this.users = users;
    }

    public void require(long userId) {
        boolean verified = users.findById(userId).map(u -> u.getEmailVerifiedAt() != null).orElse(false);
        if (!verified) {
            throw new ApiException(HttpStatus.FORBIDDEN, "email_not_verified", "Hãy xác thực email trước khi kích hoạt");
        }
    }
}
