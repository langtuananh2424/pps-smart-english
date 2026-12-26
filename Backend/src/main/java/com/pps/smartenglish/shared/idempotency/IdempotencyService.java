package com.pps.smartenglish.shared.idempotency;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pps.smartenglish.shared.error.ApiException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.util.HexFormat;
import java.util.function.Function;
import java.util.function.Supplier;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Khóa chống lặp dùng chung (system-design 6.1) cho mọi POST có Idempotency-Key.
 * Cùng (user, key, nội dung) trả lại đúng phản hồi cũ; cùng key khác nội dung là 409.
 */
@Service
public class IdempotencyService {

    public static final String HEADER = "Idempotency-Key";
    private static final int MAX_KEY_LENGTH = 100;

    public record Outcome<T>(int status, T body) {}
    public record Preparation(String resourceCode, boolean owner) {}

    private record Staged(IdempotencyRecord record, boolean owner) {}

    private final IdempotencyRepository keys;
    private final TransactionTemplate tx;
    private final ObjectMapper mapper;
    private final Clock clock;

    IdempotencyService(IdempotencyRepository keys, TransactionTemplate tx, ObjectMapper mapper, Clock clock) {
        this.keys = keys;
        this.tx = tx;
        this.mapper = mapper;
        this.clock = clock;
    }

    /**
     * Chạy action đúng một lần cho mỗi (user, key). Dòng giữ chỗ được chèn trước action trong cùng transaction với nó:
     * request đồng thời bị unique chặn, chờ request đầu xong rồi nhận lại phản hồi đã lưu. action lỗi thì rollback
     * cả dòng giữ chỗ nên client gửi lại được.
     */
    public <T> Outcome<T> execute(long userId, String key, String requestHash, int status, Class<T> type, Supplier<T> action) {
        validateKey(key);
        var existing = keys.find(userId, key);
        if (existing.isPresent()) {
            return replay(existing.get(), requestHash, type);
        }
        try {
            return tx.execute(s -> {
                var record = keys.saveAndFlush(new IdempotencyRecord(userId, key, requestHash, Instant.now(clock)));
                T result = action.get();
                keys.complete(record.getId(), status, write(result));
                return new Outcome<>(status, result);
            });
        } catch (DataIntegrityViolationException e) {
            // request đồng thời đã giữ chỗ trước; transaction của ta đã rollback, đọc lại kết quả của nó
            return replay(keys.find(userId, key).orElseThrow(() -> e), requestHash, type);
        }
    }

    /** Giữ mã đơn đã commit để các request cùng key chờ được cùng kết quả mà không giữ transaction khi gọi cổng. */
    public <T> Outcome<T> executeDeferred(long userId, String key, String hash, int status, Class<T> type,
                                         Supplier<Preparation> prepare, Function<Preparation, T> finish) {
        validateKey(key);
        var staged = stage(userId, key, hash, prepare);
        var record = staged.record();
        checkHash(record, hash);
        if (record.getResponseStatus() != 0) {
            return replay(record, hash, type);
        }
        T result = finish.apply(new Preparation(record.getResponseBody(), staged.owner()));
        if (result == null) {
            keys.discardPending(record.getId());
            return null;
        }
        if (keys.completePending(record.getId(), status, write(result)) != 0) {
            return new Outcome<>(status, result);
        }
        return replay(keys.findById(record.getId()).orElseThrow(), hash, type);
    }

    private Staged stage(long userId, String key, String hash, Supplier<Preparation> prepare) {
        var existing = keys.find(userId, key);
        if (existing.isPresent()) {
            return new Staged(existing.get(), false);
        }
        try {
            return tx.execute(s -> {
                var record = keys.saveAndFlush(new IdempotencyRecord(userId, key, hash, Instant.now(clock)));
                var prepared = prepare.get();
                record.pendingResource(prepared.resourceCode());
                return new Staged(record, prepared.owner());
            });
        } catch (DataIntegrityViolationException e) {
            return new Staged(keys.find(userId, key).orElseThrow(() -> e), false);
        }
    }

    private static void validateKey(String key) {
        if (key == null || key.isBlank() || key.length() > MAX_KEY_LENGTH) {
            throw ApiException.invalid(HEADER, "idempotency_key_invalid", MAX_KEY_LENGTH);
        }
    }

    public static String sha256(String text) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private <T> Outcome<T> replay(IdempotencyRecord record, String requestHash, Class<T> type) {
        checkHash(record, requestHash);
        if (record.getResponseStatus() == 0) {
            throw ApiException.of(HttpStatus.CONFLICT, "idempotency_key_reused");
        }
        try {
            return new Outcome<>(record.getResponseStatus(), mapper.readValue(record.getResponseBody(), type));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Cannot read the stored response", e);
        }
    }

    private static void checkHash(IdempotencyRecord record, String hash) {
        if (!record.getRequestHash().equals(hash)) {
            throw ApiException.of(HttpStatus.CONFLICT, "idempotency_key_reused");
        }
    }

    private String write(Object body) {
        try {
            return mapper.writeValueAsString(body);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }
}
