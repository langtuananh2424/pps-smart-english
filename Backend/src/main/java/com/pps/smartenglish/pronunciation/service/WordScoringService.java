package com.pps.smartenglish.pronunciation.service;

import com.pps.smartenglish.lessoncontent.phones.IpaPhones;
import com.pps.smartenglish.pronunciation.config.PronunciationProperties;
import com.pps.smartenglish.pronunciation.dto.PronunciationDtos.ScoredPhone;
import com.pps.smartenglish.pronunciation.dto.PronunciationDtos.WordScore;
import com.pps.smartenglish.pronunciation.engine.PhoneGop;
import com.pps.smartenglish.pronunciation.engine.PhoneGopClient;
import com.pps.smartenglish.pronunciation.engine.PhoneGopException;
import com.pps.smartenglish.shared.error.ApiException;
import com.pps.smartenglish.shared.ratelimit.RateLimiter;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * FR-AI-05 (D-242): chấm một lượt đọc từ trên máy chủ bằng mô hình lv-60 của speaking engine. Engine trả GOP thô từng âm; điểm 0..100
 * tính ở đây theo đúng công thức của gop.ts trên web (100·exp(GOP), điểm từ là trung bình trước khi làm tròn), để hai nơi chạy cho
 * cùng thang điểm. Không lưu âm thanh, không trừ lượt Cam; kết quả trả về cho web đi tiếp luồng lưu điểm / nộp câu như trước.
 */
@Service
public class WordScoringService {

    private static final Logger log = LoggerFactory.getLogger(WordScoringService.class);
    private static final Duration RATE_WINDOW = Duration.ofMinutes(1);

    private final PhoneGopClient engine;
    private final RateLimiter limiter;
    private final PronunciationProperties props;

    WordScoringService(PhoneGopClient engine, RateLimiter limiter, PronunciationProperties props) {
        this.engine = engine;
        this.limiter = limiter;
        this.props = props;
    }

    public WordScore score(long userId, byte[] wav, String rawPhones) {
        limiter.requireHit("rl:pronunciation-score:" + userId, props.attemptsPerMinute(), RATE_WINDOW, "pronunciation-score:" + userId);
        String phones = IpaPhones.normalise(rawPhones).orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "unknown_phone",
                "Chuỗi âm không hợp lệ"));
        requireWav(wav);
        long t0 = System.nanoTime();
        PhoneGop r;
        try {
            r = engine.score(wav, phones);
        } catch (PhoneGopException e) {
            log.warn("Chấm phát âm từ thất bại: {}", e.getMessage());
            if (e.unknownPhone()) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "unknown_phone", "Từ này chưa chấm phát âm được");
            }
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "model_unavailable", "Chưa chấm được phát âm, thử lại sau");
        }
        long totalMs = (System.nanoTime() - t0) / 1_000_000;
        // Đo tốc độ trên staging (chủ dự án yêu cầu): mỗi lượt một dòng, không có nội dung của học viên.
        log.info("pronunciation_score phones={} engine_ms={} total_ms={} audio_bytes={}", r.phones().size(), r.engineMillis(), totalMs,
                wav.length);
        if (r.noSignal() || r.tooShort()) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "too_short", "Chưa nghe rõ, đọc lại nhé");
        }
        return toScore(phones, r, totalMs);
    }

    /** Âm trả về phải đúng chuỗi đích theo thứ tự; heardAs chỉ giữ token thuộc bộ âm (token đặc biệt hay âm tiếng khác thì bỏ). */
    static WordScore toScore(String phones, PhoneGop r, long totalMs) {
        String[] target = phones.split(" ");
        if (r.phones().size() != target.length) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "model_unavailable", "Chưa chấm được phát âm, thử lại sau");
        }
        List<ScoredPhone> out = new ArrayList<>();
        double sum = 0;
        for (int i = 0; i < target.length; i++) {
            PhoneGop.Phone p = r.phones().get(i);
            double gop = Math.min(0, p.gop());
            double raw = 100 * Math.exp(gop);
            sum += raw;
            String heard = p.heard() != null && !p.heard().equals(target[i]) && IpaPhones.PHONES.contains(p.heard()) ? p.heard() : null;
            out.add(new ScoredPhone(target[i], gop, (int) Math.round(raw), heard));
        }
        return new WordScore((int) Math.round(sum / target.length), out, r.deviation(), r.engineMillis(), totalMs);
    }

    /** Chỉ nhận WAV (RIFF/WAVE) nhỏ: engine tự đổi định dạng, ở đây chặn file lạ và file lớn trước khi gửi qua mạng nội bộ. */
    private void requireWav(byte[] wav) {
        if (wav == null || wav.length < 44) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "audio_invalid", "Thiếu âm thanh");
        }
        if (wav.length > props.engine().maxAudioBytes()) {
            throw new ApiException(HttpStatus.PAYLOAD_TOO_LARGE, "audio_too_large", "Đoạn ghi âm quá dài");
        }
        if (!tag(wav, 0, "RIFF") || !tag(wav, 8, "WAVE")) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "audio_invalid", "Âm thanh phải là WAV");
        }
    }

    private static boolean tag(byte[] b, int at, String s) {
        for (int i = 0; i < 4; i++) {
            if (b[at + i] != s.charAt(i)) {
                return false;
            }
        }
        return true;
    }
}
