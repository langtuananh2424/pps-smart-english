package com.pps.smartenglish.commerce.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pps.smartenglish.shared.error.ApiException;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.CountDownLatch;
import org.junit.jupiter.api.Test;
import org.springframework.boot.convert.ApplicationConversionService;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class PayosGatewayTest {

    private final ApplicationContextRunner context = new ApplicationContextRunner()
            .withInitializer(c -> c.getBeanFactory().setConversionService(ApplicationConversionService.getSharedInstance()))
            .withBean(ObjectMapper.class, ObjectMapper::new)
            .withUserConfiguration(PayosGateway.class, PaymentGatewayRegistry.class);

    @Test
    void gatewayOffByDefaultAndUnknownActiveGatewayFailsStartup() {
        context.run(c -> assertThat(c).doesNotHaveBean(PayosGateway.class));
        context.withPropertyValues("app.payment.provider=payos").run(c -> {
            assertThat(c).hasFailed();
            assertThat(c.getStartupFailure()).hasStackTraceContaining("PAYMENT_PROVIDER");
        });
    }

    @Test
    void enabledGatewayNamesAllMissingSettings() {
        context.withPropertyValues("app.payment.payos.enabled=true").run(c -> {
            assertThat(c).hasFailed();
            assertThat(c.getStartupFailure()).hasStackTraceContaining("PAYOS_CLIENT_ID")
                    .hasStackTraceContaining("PAYOS_API_KEY").hasStackTraceContaining("PAYOS_CHECKSUM_KEY")
                    .hasStackTraceContaining("PAYOS_RETURN_URL").hasStackTraceContaining("PAYOS_CANCEL_URL");
        });
    }

    @Test
    void sendsSignedRequestAndUsesTransferContentReturnedByPayos() {
        try (var stub = new PayosStub()) {
            var gateway = gateway(stub, Duration.ofSeconds(4));
            var reservation = gateway.reserveLink().orElseThrow();
            assertThat(reservation.providerOrderCode()).isBetween(1L, 9_007_199_254_740_991L);
            var expiresAt = Instant.parse("2027-01-01T00:00:00Z");
            var link = gateway.createPaymentLink(new PaymentGateway.LinkRequest(
                    "ORD-ABC123", 42000, "irrelevant", expiresAt, reservation.providerOrderCode()));

            var request = stub.request;
            assertThat(stub.clientHeader).isEqualTo(PayosStub.CLIENT);
            assertThat(stub.keyHeader).isEqualTo(PayosStub.KEY);
            assertThat(request.path("orderCode").asLong()).isEqualTo(reservation.providerOrderCode());
            assertThat(request.path("amount").asLong()).isEqualTo(42000);
            assertThat(request.path("description").asText()).isEqualTo("ORDABC123");
            assertThat(request.path("expiredAt").asLong()).isEqualTo(expiresAt.getEpochSecond());
            assertThat(request.path("signature").asText()).isEqualTo(PayosStub.signature(
                    "amount=42000&cancelUrl=" + PayosStub.CANCEL + "&description=ORDABC123&orderCode="
                            + reservation.providerOrderCode() + "&returnUrl=" + PayosStub.RETURN));
            assertThat(link).isEqualTo(new PaymentGateway.Link("link-" + reservation.providerOrderCode(),
                    "QR-raw-from-payos", PayosStub.TRANSFER));
        }
    }

    @Test
    void mapsHttpFailureAndTimeoutToPaymentUnavailable() {
        try (var stub = new PayosStub()) {
            var request = new PaymentGateway.LinkRequest("ORD-ABC123", 42000, "", Instant.now(), 123L);
            stub.rejectCreate = true;
            assertThatThrownBy(() -> gateway(stub, Duration.ofSeconds(4)).createPaymentLink(request))
                    .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.getCode()).isEqualTo("payment_unavailable"));
            stub.rejectCreate = false;
            stub.releaseCreate = new CountDownLatch(1);
            try {
                assertThatThrownBy(() -> gateway(stub, Duration.ofMillis(300)).createPaymentLink(request))
                        .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.getCode()).isEqualTo("payment_unavailable"));
            } finally {
                stub.releaseCreate.countDown();
            }
        }
    }

    @Test
    void cancelsCreatedLinkWithMissingQr() {
        try (var stub = new PayosStub()) {
            stub.omitQr = true;
            var request = new PaymentGateway.LinkRequest("ORD-ABC123", 42000, "", Instant.now(), 123L);
            assertThatThrownBy(() -> gateway(stub, Duration.ofSeconds(4)).createPaymentLink(request))
                    .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.getCode()).isEqualTo("payment_unavailable"));
            assertThat(stub.cancels.get()).isEqualTo(1);
        }
    }

    private static PayosGateway gateway(PayosStub stub, Duration deadline) {
        return new PayosGateway(new ObjectMapper(), PayosStub.CLIENT, PayosStub.KEY, PayosStub.CHECKSUM,
                PayosStub.RETURN, PayosStub.CANCEL, stub.url(), Duration.ofSeconds(2), deadline);
    }
}
