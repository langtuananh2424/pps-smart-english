package com.pps.smartenglish.auth.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import org.junit.jupiter.api.Test;

class AdminBootstrapRunnerTest {

    private final AdminBootstrapService service = mock(AdminBootstrapService.class);

    @Test
    void doesNothingWithoutConfig() {
        new AdminBootstrapRunner(service, "", "", "", "").run(null);
        new AdminBootstrapRunner(service, "   ", "  ", "", "").run(null);
        verifyNoInteractions(service);
    }

    @Test
    void passwordOrEmailWithoutUsernameStopsStartup() {
        // cấu hình kiểu cũ chỉ có ADMIN_EMAIL: dừng hẳn để người vận hành biết phải thêm ADMIN_USERNAME
        assertThatThrownBy(() -> new AdminBootstrapRunner(service, "", "", "admin-pass-0123", "").run(null))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("ADMIN_USERNAME");
        assertThatThrownBy(() -> new AdminBootstrapRunner(service, "", "admin@example.com", "admin-pass-0123", "").run(null))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("ADMIN_USERNAME");
        verifyNoInteractions(service);
    }

    @Test
    void delegatesWhenUsernameIsSet() {
        new AdminBootstrapRunner(service, "admin", "", "admin-pass-0123", "Chủ dự án").run(null);
        verify(service).ensure("admin", "", "admin-pass-0123", "Chủ dự án");
    }
}
