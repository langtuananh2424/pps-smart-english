package com.pps.smartenglish.commerce.payment;

import java.util.List;
import java.util.Optional;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class PaymentGatewayRegistry {

    private final List<PaymentGateway> gateways;
    private final Optional<PaymentGateway> active;

    PaymentGatewayRegistry(ObjectProvider<PaymentGateway> gateways, @Value("${app.payment.provider:}") String provider) {
        this.gateways = gateways.orderedStream().toList();
        this.active = provider.isBlank() ? this.gateways.stream().findFirst()
                : Optional.of(find(provider.strip()).orElseThrow(
                        () -> new IllegalStateException("PAYMENT_PROVIDER must name an enabled payment gateway")));
    }

    public Optional<PaymentGateway> active() {
        return active;
    }

    public boolean simulatable(String orderProvider) {
        return active.filter(FakePaymentGateway.class::isInstance)
                .filter(g -> g.providerCode().equals(orderProvider)).isPresent();
    }

    public Optional<PaymentGateway> find(String providerCode) {
        return gateways.stream().filter(g -> g.providerCode().equalsIgnoreCase(providerCode)).findFirst();
    }
}
