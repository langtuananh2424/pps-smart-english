package com.pps.smartenglish.auth.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/** Khởi động xong (Flyway đã chạy) thì đảm bảo có admin theo app.bootstrap-admin; để trống email thì bỏ qua. */
@Component
class AdminBootstrapRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminBootstrapRunner.class);

    private final AdminBootstrapService bootstrap;
    private final String email;
    private final String password;
    private final String displayName;

    AdminBootstrapRunner(AdminBootstrapService bootstrap,
                         @Value("${app.bootstrap-admin.email:}") String email,
                         @Value("${app.bootstrap-admin.password:}") String password,
                         @Value("${app.bootstrap-admin.display-name:}") String displayName) {
        this.bootstrap = bootstrap;
        this.email = email;
        this.password = password;
        this.displayName = displayName;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (email.isBlank()) {
            if (!password.isEmpty()) {
                throw new IllegalStateException("Có ADMIN_PASSWORD nhưng thiếu ADMIN_EMAIL");
            }
            log.debug("Không cấu hình ADMIN_EMAIL, bỏ qua tạo admin");
            return;
        }
        bootstrap.ensure(email, password, displayName);
    }
}
