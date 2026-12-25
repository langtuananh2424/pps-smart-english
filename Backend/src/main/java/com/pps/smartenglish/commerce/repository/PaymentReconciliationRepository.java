package com.pps.smartenglish.commerce.repository;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class PaymentReconciliationRepository {

    private final JdbcClient jdbc;

    PaymentReconciliationRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<Long> claimPayosOrder(Instant now, Instant cutoff, Duration minDelay) {
        // Đặt lần hỏi tiếp theo trước khi gọi mạng để các instance không cùng chọn một đơn.
        return jdbc.sql("""
                WITH due AS (
                    SELECT id FROM orders
                    WHERE provider = 'payos' AND status <> 'PAID' AND provider_order_code IS NOT NULL
                        AND expires_at > :cutoff AND next_payment_check_at <= :now
                    ORDER BY next_payment_check_at NULLS FIRST, expires_at, id -- đơn chờ lâu nhất trước, không bỏ đói đơn mới
                    LIMIT 1 FOR UPDATE SKIP LOCKED
                )
                UPDATE orders o SET payment_check_attempts = LEAST(o.payment_check_attempts + 1, 5),
                    next_payment_check_at = CAST(:now AS timestamptz)
                        + GREATEST(:minDelay, 60 * (1 << o.payment_check_attempts)) * interval '1 second'
                FROM due WHERE o.id = due.id
                RETURNING o.provider_order_code
                """).param("cutoff", Timestamp.from(cutoff)).param("now", Timestamp.from(now))
                .param("minDelay", minDelay.toSeconds()).query(Long.class).optional();
    }
}
