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
        new AdminBootstrapRunner(service, "", "", "").run(null);
        new AdminBootstrapRunner(service, "   ", "", "").run(null);
        verifyNoInteractions(service);
    }

    @Test
    void passwordWithoutEmailStopsStartup() {
        assertThatThrownBy(() -> new AdminBootstrapRunner(service, "", "admin-pass-0123", "").run(null))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("ADMIN_EMAIL");
        verifyNoInteractions(service);
    }

    @Test
    void delegatesWhenEmailIsSet() {
        new AdminBootstrapRunner(service, "admin@example.com", "admin-pass-0123", "Chủ dự án").run(null);
        verify(service).ensure("admin@example.com", "admin-pass-0123", "Chủ dự án");
    }
}
