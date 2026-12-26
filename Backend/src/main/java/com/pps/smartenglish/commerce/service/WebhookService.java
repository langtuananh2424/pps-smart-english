package com.pps.smartenglish.commerce.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.commerce.payment.InvalidWebhookSignatureException;
import com.pps.smartenglish.commerce.payment.PaymentGateway.PaidEvent;
import com.pps.smartenglish.commerce.payment.PaymentGatewayRegistry;
import com.pps.smartenglish.commerce.repository.PaymentTransactionRepository;
import com.pps.smartenglish.shared.error.ApiException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/** FR-COM-02: điểm vào duy nhất của webhook, cũng được endpoint giả lập dev gọi để đi đúng luồng thật. */
@Service
public class WebhookService {

    private final PaymentGatewayRegistry gateways;
    private final PaymentProcessor processor;
    private final PaymentTransactionRepository transactions;

    WebhookService(PaymentGatewayRegistry gateways, PaymentProcessor processor, PaymentTransactionRepository transactions) {
        this.gateways = gateways;
        this.processor = processor;
        this.transactions = transactions;
    }

    public ProcessOutcome handle(String provider, JsonNode body) {
        var gateway = gateways.find(provider)
                .orElseThrow(() -> ApiException.of(HttpStatus.NOT_FOUND, "provider_not_found"));
        try {
            var parsed = gateway.parseWebhook(body);
            if (parsed.isEmpty()) {
                return ProcessOutcome.IGNORED;
            }
            var paid = parsed.get();
            return process(gateway.providerCode(), paid, paid.providerOrderCode() == null ? body : null);
        } catch (InvalidWebhookSignatureException e) {
            throw ApiException.of(HttpStatus.UNAUTHORIZED, "invalid_signature");
        }
    }

    // Đọc lại sau khi transaction xử lý đã rollback vì hai nguồn có thể cùng nhận một giao dịch.
    ProcessOutcome process(String provider, PaidEvent paid, JsonNode raw) {
        try {
            return processor.process(provider, paid, raw);
        } catch (DataIntegrityViolationException e) {
            if (transactions.existsByProviderAndProviderRef(provider, paid.reference())) {
                return ProcessOutcome.DUPLICATE;
            }
            throw e;
        }
    }
}
