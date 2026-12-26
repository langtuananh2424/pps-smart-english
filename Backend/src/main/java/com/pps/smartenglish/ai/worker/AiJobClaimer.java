package com.pps.smartenglish.ai.worker;

import com.pps.smartenglish.ai.config.AiProperties;
import com.pps.smartenglish.ai.domain.AiJob;
import com.pps.smartenglish.ai.domain.AiJobKind;
import com.pps.smartenglish.ai.repository.AiJobRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Lấy job đến hạn bằng SKIP LOCKED rồi đặt RUNNING; nhiều worker/instance không bao giờ lấy trùng một job.
 * Job hết lease mà đã hết lượt thử thì chỉ ghi nhận id trong transaction claim, rồi FAILED ở transaction riêng sau khi claim commit:
 * khóa dòng job rồi mới khóa dòng lượt (bên trong fail) sẽ ngược thứ tự "lượt trước" và deadlock với worker đang fail cùng job.
 */
@Component
public class AiJobClaimer {

    private static final Logger log = LoggerFactory.getLogger(AiJobClaimer.class);

    /** Dư cho đọc file và ghi kết quả ngoài các lời gọi có timeout. */
    private static final Duration LEASE_MARGIN = Duration.ofSeconds(30);

    private record Claimed(List<Long> ids, List<Long> stale) {}

    private final AiJobRepository jobs;
    private final AiJobFinisher finisher;
    private final TransactionTemplate tx;
    private final Clock clock;
    private final ResultNotifier notifier;
    private final Map<AiJobKind, Duration> leases = new EnumMap<>(AiJobKind.class);

    AiJobClaimer(AiJobRepository jobs, AiJobFinisher finisher, TransactionTemplate tx, Clock clock, ResultNotifier notifier,
                 List<AiJobHandler> handlers, AiProperties props) {
        this.notifier = notifier;
        // suy từ timeout đang cấu hình: lease ngắn hơn thì job còn đang chạy bị lấy lại
        handlers.forEach(h -> leases.put(h.kind(), props.requestTimeout().plus(h.maxExternalTime()).plus(LEASE_MARGIN)));
        this.jobs = jobs;
        this.finisher = finisher;
        this.tx = tx;
        this.clock = clock;
    }

    public List<AiJob> claim(int limit) {
        Claimed c = tx.execute(status -> claimInTx(limit));
        for (Long id : c.stale()) {
            // đọc lại: worker khác có thể đã xong job này trong lúc chờ; fail() còn điều kiện RUNNING và attempts nên an toàn
            // claim đã commit, fail() có transaction riêng: một job lỗi không được làm mất các job đã lấy
            try {
                jobs.findById(id).filter(j -> AiJob.RUNNING.equals(j.getStatus())).ifPresent(j -> {
                    if (AiJob.FAILED.equals(finisher.fail(j, false, "No attempts left"))) {
                        notifier.failed(j);
                    }
                });
            } catch (RuntimeException e) {
                log.error("Could not fail stale job {}: {}", id, e.getClass().getSimpleName());
            }
        }
        // findAllById không giữ thứ tự: trả đúng thứ tự khóa (run_after, id) để job chờ (bộ phản xạ) chạy sau job nó chờ
        return c.ids().isEmpty() ? List.of() : jobs.findAllById(c.ids()).stream()
                .sorted(java.util.Comparator.comparingInt(j -> c.ids().indexOf(j.getId()))).toList();
    }

    private Claimed claimInTx(int limit) {
        Instant now = Instant.now(clock);
        List<Long> claimed = new ArrayList<>();
        List<Long> stale = new ArrayList<>();
        for (Long id : jobs.lockDue(now, limit)) {
            var job = jobs.findById(id).orElseThrow();
            if (AiJob.RUNNING.equals(job.getStatus()) && job.getAttempts() >= AiJobFinisher.MAX_ATTEMPTS) {
                stale.add(id);
                continue;
            }
            jobs.markRunning(id, now.plus(leases.get(job.getKind())), now);
            claimed.add(id);
        }
        return new Claimed(claimed, stale);
    }
}
