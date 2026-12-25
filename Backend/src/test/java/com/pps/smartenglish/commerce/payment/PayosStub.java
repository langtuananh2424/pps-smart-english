package com.pps.smartenglish.commerce.payment;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

class PayosStub implements AutoCloseable {

    static final String CLIENT = "test-client";
    static final String KEY = "test-api-key";
    static final String CHECKSUM = "test-checksum";
    static final String RETURN = "https://example.test/return";
    static final String CANCEL = "https://example.test/cancel";
    static final String TRANSFER = "VQR PAYOS ACTUAL";

    private final HttpServer server;
    private final ObjectMapper json = new ObjectMapper();
    final AtomicInteger creates = new AtomicInteger();
    final AtomicInteger cancels = new AtomicInteger();
    final java.util.Set<Long> failedReads = ConcurrentHashMap.newKeySet();
    final Map<Long, List<Map<String, Object>>> settled = new ConcurrentHashMap<>();
    final Map<Long, AtomicInteger> reads = new ConcurrentHashMap<>();
    volatile boolean rejectCreate;
    volatile boolean omitQr;
    volatile CountDownLatch releaseCreate;
    volatile CountDownLatch creating = new CountDownLatch(1);
    volatile JsonNode request;
    volatile String clientHeader;
    volatile String keyHeader;

    PayosStub() {
        try {
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        server.createContext("/v2/payment-requests", this::handle);
        server.start();
    }

    String url() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    private void handle(HttpExchange exchange) throws IOException {
        try (exchange) {
            String path = exchange.getRequestURI().getPath();
            if (path.endsWith("/cancel")) {
                cancels.incrementAndGet();
                respond(exchange, 200, Map.of("code", "00", "data", Map.of()));
                return;
            }
            if ("POST".equals(exchange.getRequestMethod())) {
                creates.incrementAndGet();
                clientHeader = exchange.getRequestHeaders().getFirst("x-client-id");
                keyHeader = exchange.getRequestHeaders().getFirst("x-api-key");
                request = json.readTree(exchange.getRequestBody());
                creating.countDown();
                var gate = releaseCreate;
                if (gate != null) {
                    try {
                        gate.await(8, TimeUnit.SECONDS);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                }
                if (rejectCreate) {
                    respond(exchange, 502, Map.of("code", "99"));
                    return;
                }
                respond(exchange, 200, Map.of("code", "00", "data", Map.of(
                        "paymentLinkId", "link-" + request.path("orderCode").asLong(),
                        "qrCode", omitQr ? "" : "QR-raw-from-payos", "description", TRANSFER)));
                return;
            }
            long code = Long.parseLong(path.substring(path.lastIndexOf('/') + 1));
            reads.computeIfAbsent(code, ignored -> new AtomicInteger()).incrementAndGet();
            if (failedReads.contains(code)) {
                respond(exchange, 502, Map.of("code", "99"));
                return;
            }
            var transactions = settled.get(code);
            respond(exchange, 200, Map.of("code", "00", "data", Map.of("orderCode", code,
                    "status", transactions == null ? "PENDING" : "PAID",
                    "transactions", transactions == null ? List.of() : transactions)));
        }
    }

    private void respond(HttpExchange exchange, int status, Object body) throws IOException {
        byte[] bytes = json.writeValueAsBytes(body);
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
    }

    ObjectNode webhook(long orderCode, long amount, String reference, boolean success, String code) {
        var data = json.createObjectNode().put("orderCode", orderCode).put("reference", reference)
                .putNull("counterAccountName").put("code", code).put("amount", amount);
        String canonical = "amount=" + amount + "&code=" + code + "&counterAccountName=&orderCode=" + orderCode
                + "&reference=" + reference;
        return json.createObjectNode().put("success", success).put("code", code).put("signature", signature(canonical))
                .set("data", data);
    }

    static String signature(String canonical) {
        try {
            var mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(CHECKSUM.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(canonical.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    @Override
    public void close() {
        server.stop(0);
    }
}
