package com.pps.smartenglish.pronunciation.service;

import com.pps.smartenglish.lessoncontent.LessonContentDtos.PronunciationTarget;
import com.pps.smartenglish.lessoncontent.LessonGlossaryService;
import com.pps.smartenglish.lms.service.LessonViewAccess;
import com.pps.smartenglish.pronunciation.config.PronunciationProperties;
import com.pps.smartenglish.pronunciation.domain.WordProgress;
import com.pps.smartenglish.pronunciation.dto.PronunciationDtos.AttemptRequest;
import com.pps.smartenglish.pronunciation.dto.PronunciationDtos.AttemptResult;
import com.pps.smartenglish.pronunciation.dto.PronunciationDtos.WordProgressView;
import com.pps.smartenglish.pronunciation.repository.WordPronunciationRepository;
import com.pps.smartenglish.retention.service.XpService;
import com.pps.smartenglish.shared.error.ApiException;
import com.pps.smartenglish.shared.ratelimit.RateLimiter;
import java.time.Duration;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * FR-AI-05 (D-238): lưu lượt luyện phát âm một mục glossary. Quyền theo bản ghi: mục phải thuộc bài học viên đang được xem,
 * cùng luật với trình phát bài (LessonViewAccess), nên đổi glossaryId cũng không ghi được vào bài chưa mua hay chưa mở.
 */
@Service
public class PronunciationService {

    /** Nguồn XP trong xp_events (CHECK ở V84). */
    static final String XP_SOURCE = "PRONUNCIATION";
    private static final Duration RATE_WINDOW = Duration.ofMinutes(1);

    private final LessonGlossaryService glossary;
    private final LessonViewAccess lessons;
    private final WordPronunciationRepository words;
    private final XpService xp;
    private final RateLimiter limiter;
    private final PronunciationProperties props;
    private final TransactionTemplate tx;

    PronunciationService(LessonGlossaryService glossary, LessonViewAccess lessons, WordPronunciationRepository words, XpService xp,
                         RateLimiter limiter, PronunciationProperties props, TransactionTemplate tx) {
        this.glossary = glossary;
        this.lessons = lessons;
        this.words = words;
        this.xp = xp;
        this.limiter = limiter;
        this.props = props;
        this.tx = tx;
    }

    public WordProgressView progress(long userId, long glossaryId) {
        requireViewable(userId, glossaryId);
        return words.findProgress(userId, glossaryId)
                .map(p -> new WordProgressView(glossaryId, true, p.bestScore(), p.attempts()))
                .orElseGet(() -> new WordProgressView(glossaryId, false, null, 0));
    }

    public AttemptResult record(long userId, AttemptRequest req) {
        limiter.requireHit("rl:pronunciation:" + userId, props.attemptsPerMinute(), RATE_WINDOW, "pronunciation:" + userId);
        long glossaryId = req.glossaryId();
        if (requireViewable(userId, glossaryId).phones() == null) {
            throw new ApiException(HttpStatus.CONFLICT, "pronunciation_unavailable", "Từ này chưa có cách phát âm để luyện");
        }
        Saved saved;
        try {
            // lượt và tiến độ cùng một transaction ngắn: không có lượt nào được đếm mà thiếu dòng lượt, hay ngược lại
            saved = tx.execute(s -> {
                long attemptId = words.insertAttempt(userId, glossaryId, req.score());
                return new Saved(attemptId, words.upsertProgress(userId, glossaryId, req.score()));
            });
        } catch (DataIntegrityViolationException e) {
            throw notFound(); // mục vừa bị Biên tập viên xóa giữa lúc kiểm và lúc ghi
        }
        // XP sau khi lượt đã commit, bằng transaction riêng của XpService. Không truyền attemptId: cột xp_events.attempt_id
        // là mã lượt làm bài tập, ghi mã lượt phát âm vào đó sẽ làm màn kết quả bài tập báo nhầm XP.
        int amount = props.xpPerAttempt();
        boolean granted = xp.grant(userId, XP_SOURCE, saved.attemptId(), amount);
        WordProgress p = saved.progress();
        return new AttemptResult(glossaryId, p.bestScore(), p.attempts(), granted ? amount : 0);
    }

    /** 404 glossary_not_found nếu không có mục; 404/403 theo luật xem bài nếu bài không công khai hoặc chưa được xem. */
    private PronunciationTarget requireViewable(long userId, long glossaryId) {
        var target = glossary.pronunciationTarget(glossaryId);
        lessons.require(target.lessonId(), userId);
        return target;
    }

    private static ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "glossary_not_found", "Không tìm thấy mục glossary");
    }

    private record Saved(long attemptId, WordProgress progress) {}
}
