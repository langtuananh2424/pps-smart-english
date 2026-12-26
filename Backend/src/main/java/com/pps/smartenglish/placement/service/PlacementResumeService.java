package com.pps.smartenglish.placement.service;

import com.pps.smartenglish.placement.dto.PlacementLiveDtos.Resumed;
import com.pps.smartenglish.placement.repository.PlacementAttemptRepository;
import com.pps.smartenglish.shared.error.ApiException;
import com.pps.smartenglish.shared.ratelimit.RateLimiter;
import java.time.Duration;
import java.util.Locale;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Vào lại lượt trên máy khác bằng số điện thoại và mã dự thi (15.4). Token mới làm máy cũ mất quyền. */
@Service
public class PlacementResumeService {

    private static final Duration WINDOW = Duration.ofHours(1);
    private static final Pattern IGNORED = Pattern.compile("(?U)[\\s\\-]");

    private final PlacementAttemptRepository attempts;
    private final RateLimiter limiter;
    private final int limit;

    PlacementResumeService(PlacementAttemptRepository attempts, RateLimiter limiter,
                           @Value("${app.placement.resume-limit:10}") int limit) {
        this.attempts = attempts;
        this.limiter = limiter;
        this.limit = limit;
    }

    @Transactional
    public Resumed resume(String ip, String rawPhone, String rawCode) {
        String phone = VnPhone.normalize(rawPhone).orElse(null);
        // đếm trước rồi xóa khi đúng: chỉ lần sai còn lại trong bộ đếm, kể cả khi gửi song song; khóa không chứa số thô
        String key = "placement:resume:" + ip + ":" + PlacementTokens.hash(phone == null ? String.valueOf(rawPhone) : phone);
        limiter.requireHit(key, limit, WINDOW, key);
        String code = rawCode == null ? "" : IGNORED.matcher(rawCode).replaceAll("").toUpperCase(Locale.ROOT);
        var a = attempts.findIdByExamCode(code).flatMap(attempts::lockById)
                .filter(found -> phone != null && phone.equals(found.getPhone()))
                .orElseThrow(() -> ApiException.of(HttpStatus.NOT_FOUND, "placement_code_invalid"));
        limiter.reset(key, key);
        if (a.getUserId() != null) {
            throw ApiException.of(HttpStatus.CONFLICT, "placement_login_required");
        }
        String token = PlacementTokens.generate();
        a.renewGuestToken(PlacementTokens.hash(token));
        attempts.save(a);
        return new Resumed(a.getId(), token);
    }
}
