package com.pps.smartenglish.commerce.payment;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.pps.smartenglish.shared.error.ApiException;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.stream.Collectors;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "app.payment.payos", name = "enabled", havingValue = "true")
public class PayosGateway implements PaymentGateway {

    public static final String PROVIDER = "payos";
    private static final long MAX_ORDER_CODE = 9_007_199_254_740_991L;
    private static final String REQUESTS = "/v2/payment-requests";
    private static final String ALGORITHM = "HmacSHA256";
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final int MAX_RESPONSE_BYTES = 1_048_576;

    private final ObjectMapper json;
    private final HttpClient http;
    private final String clientId;
    private final String apiKey;
    private final byte[] checksumKey;
    private final String returnUrl;
    private final String cancelUrl;
    private final String baseUrl;
    private final Duration requestTimeout;

    PayosGateway(ObjectMapper json,
                 @Value("${app.payment.payos.client-id:}") String clientId,
                 @Value("${app.payment.payos.api-key:}") String apiKey,
                 @Value("${app.payment.payos.checksum-key:}") String checksumKey,
                 @Value("${app.payment.payos.return-url:}") String returnUrl,
                 @Value("${app.payment.payos.cancel-url:}") String cancelUrl,
                 @Value("${app.payment.payos.base-url:https://api-merchant.payos.vn}") String baseUrl,
                 @Value("${app.payment.payos.connect-timeout:PT5S}") Duration connectTimeout,
                 @Value("${app.payment.payos.request-timeout:PT10S}") Duration requestTimeout) {
        var required = new TreeMap<>(Map.of("PAYOS_CLIENT_ID", clientId, "PAYOS_API_KEY", apiKey,
                "PAYOS_CHECKSUM_KEY", checksumKey, "PAYOS_RETURN_URL", returnUrl, "PAYOS_CANCEL_URL", cancelUrl));
        var missing = required.entrySet().stream().filter(e -> e.getValue().isBlank()).map(Map.Entry::getKey).toList();
        if (!missing.isEmpty()) {
            throw new IllegalStateException("Missing payOS settings: " + String.join(", ", missing));
        }
        this.json = json;
        this.http = HttpClient.newBuilder().connectTimeout(connectTimeout).build();
        this.clientId = clientId;
        this.apiKey = apiKey;
        this.checksumKey = checksumKey.getBytes(StandardCharsets.UTF_8);
        this.returnUrl = returnUrl;
        this.cancelUrl = cancelUrl;
        this.baseUrl = baseUrl.replaceFirst("/+$", "");
        if (requestTimeout.toMillis() <= 0) {
            throw new IllegalStateException("PAYOS_REQUEST_TIMEOUT must be positive");
        }
        this.requestTimeout = requestTimeout;
    }

    @Override
    public String providerCode() {
        return PROVIDER;
    }

    @Override
    public Optional<LinkReservation> reserveLink() {
        return Optional.of(new LinkReservation(RANDOM.nextLong(1, MAX_ORDER_CODE + 1), requestTimeout));
    }

    @Override
    public Link createPaymentLink(LinkRequest request) {
        long orderCode = request.providerOrderCode();
        // Dùng tối đa 9 ký tự để tương thích với kênh liên kết trực tiếp.
        String description = request.orderCode().replace("-", "");
        var body = json.createObjectNode().put("orderCode", orderCode).put("amount", request.amountVnd())
                .put("description", description).put("returnUrl", returnUrl).put("cancelUrl", cancelUrl)
                .put("expiredAt", request.expiresAt().getEpochSecond());
        body.put("signature", HexFormat.of().formatHex(sign(Map.of(
                "amount", Long.toString(request.amountVnd()), "cancelUrl", cancelUrl, "description", description,
                "orderCode", Long.toString(orderCode), "returnUrl", returnUrl))));
        var data = call(REQUESTS, body);
        String id = data.path("paymentLinkId").asText("");
        String qr = data.path("qrCode").asText("");
        String content = data.path("description").asText("");
        if (id.isBlank() || qr.isBlank() || content.isBlank()) {
            if (!id.isBlank()) {
                discardLink(orderCode);
            }
            throw unavailable();
        }
        return new Link(id, qr, content);
    }

    private void discardLink(long orderCode) {
        try {
            call(REQUESTS + "/" + orderCode + "/cancel", json.createObjectNode());
        } catch (ApiException e) {
            // Lỗi hủy không thay đổi lỗi tạo mã đã trả cho học viên.
        }
    }

    public List<PaidEvent> paidTransactions(long orderCode) {
        var data = call(REQUESTS + "/" + orderCode, null);
        if (!"PAID".equals(data.path("status").asText())) {
            return List.of();
        }
        var transactions = data.path("transactions");
        if (numericOrderCode(data) != orderCode || !transactions.isArray() || transactions.isEmpty()) {
            throw unavailable();
        }
        var paid = new ArrayList<PaidEvent>();
        for (var transaction : transactions) {
            paid.add(toPaidEvent(transaction, orderCode).orElseThrow(PayosGateway::unavailable));
        }
        return paid;
    }

    @Override
    public Optional<PaidEvent> parseWebhook(JsonNode body) {
        var data = body.path("data");
        var signature = body.path("signature");
        if (!data.isObject() || !signature.isTextual() || !validSignature(data, signature.asText())) {
            throw new InvalidWebhookSignatureException();
        }
        if (!body.path("success").asBoolean(false) || !"00".equals(body.path("code").asText())
                || !"00".equals(data.path("code").asText())) {
            return Optional.empty();
        }
        return toPaidEvent(data, numericOrderCode(data));
    }

    private static long numericOrderCode(JsonNode data) {
        var code = data.path("orderCode");
        return code.isIntegralNumber() && code.canConvertToLong() ? code.asLong() : 0;
    }

    private static Optional<PaidEvent> toPaidEvent(JsonNode data, long orderCode) {
        var amount = data.path("amount");
        var reference = data.path("reference").asText("");
        if (orderCode <= 0 || orderCode > MAX_ORDER_CODE || !amount.isIntegralNumber() || !amount.canConvertToLong()
                || amount.asLong() <= 0 || reference.isBlank() || reference.length() > 100) {
            return Optional.empty();
        }
        return Optional.of(new PaidEvent(null, amount.asLong(), reference, orderCode));
    }

    private boolean validSignature(JsonNode data, String signature) {
        if (signature.length() != 64) {
            return false;
        }
        var fields = new TreeMap<String, String>();
        data.fields().forEachRemaining(e -> {
            var value = e.getValue();
            String text = value.isNull() ? "" : value.isValueNode() ? value.asText() : value.toString();
            fields.put(e.getKey(), "null".equals(text) || "undefined".equals(text) ? "" : text);
        });
        try {
            return MessageDigest.isEqual(sign(fields), HexFormat.of().parseHex(signature));
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private byte[] sign(Map<String, String> fields) {
        String joined = new TreeMap<>(fields).entrySet().stream().map(e -> e.getKey() + "=" + e.getValue())
                .collect(Collectors.joining("&"));
        try {
            var mac = Mac.getInstance(ALGORITHM);
            mac.init(new SecretKeySpec(checksumKey, ALGORITHM));
            return mac.doFinal(joined.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    private JsonNode call(String path, ObjectNode body) {
        var builder = HttpRequest.newBuilder(URI.create(baseUrl + path)).timeout(requestTimeout)
                .header("x-client-id", clientId).header("x-api-key", apiKey);
        var request = body == null ? builder.GET().build() : builder.header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body.toString())).build();
        // Ném lỗi trong consumer làm HttpClient hủy phản hồi; future chỉ xong khi đọc hết thân nên timeout tổng vẫn áp dụng.
        var received = new ByteArrayOutputStream();
        var pending = http.sendAsync(request, HttpResponse.BodyHandlers.ofByteArrayConsumer(chunk -> chunk.ifPresent(bytes -> {
            if (received.size() + bytes.length > MAX_RESPONSE_BYTES) {
                throw new UncheckedIOException(new IOException("payOS response too large"));
            }
            received.writeBytes(bytes);
        })));
        try {
            var response = pending.get(requestTimeout.toMillis(), TimeUnit.MILLISECONDS);
            if (response.statusCode() != 200) {
                throw unavailable();
            }
            var result = json.readTree(received.toByteArray());
            if (result == null || !"00".equals(result.path("code").asText()) || !result.path("data").isObject()) {
                throw unavailable();
            }
            return result.path("data");
        } catch (InterruptedException e) {
            pending.cancel(true);
            Thread.currentThread().interrupt();
            throw unavailable();
        } catch (TimeoutException e) {
            pending.cancel(true);
            throw unavailable();
        } catch (IOException | ExecutionException e) {
            throw unavailable();
        }
    }

    private static ApiException unavailable() {
        return ApiException.of(HttpStatus.SERVICE_UNAVAILABLE, "payment_unavailable");
    }
}
