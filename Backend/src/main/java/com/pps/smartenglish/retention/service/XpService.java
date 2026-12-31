package com.pps.smartenglish.retention.service;

import com.pps.smartenglish.profile.repository.UserProfileRepository;
import com.pps.smartenglish.retention.config.RetentionProperties;
import com.pps.smartenglish.retention.dto.AttemptXpView;
import com.pps.smartenglish.retention.repository.XpEventRepository;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** FR-RET-02: cộng XP qua xp_events (unique chống cộng trùng). */
@Service
public class XpService {

    static final String VOCAB_PRACTICE = "VOCAB_PRACTICE";

    private final XpEventRepository events;
    private final UserProfileRepository profiles;
    private final RetentionProperties props;

    XpService(XpEventRepository events, UserProfileRepository profiles, RetentionProperties props) {
        this.events = events;
        this.profiles = profiles;
        this.props = props;
    }

    /** Lọc theo userId nên lượt của người khác chỉ trả danh sách rỗng, không lộ gì. */
    @Transactional(readOnly = true)
    public AttemptXpView earnedByAttempt(long userId, long attemptId) {
        var items = events.findByUserIdAndAttemptIdOrderByIdAsc(userId, attemptId).stream()
                .map(e -> new AttemptXpView.Item(e.getSource(), e.getXp()))
                .toList();
        return new AttemptXpView(items, items.stream().mapToInt(AttemptXpView.Item::xp).sum(), props.xp().highScorePercent());
    }

    /** XP bài giảng đã nhận (0 nếu chưa xem xong hoặc bài thuộc người khác: lọc theo userId nên không lộ gì). */
    @Transactional(readOnly = true)
    public int earnedByLesson(long userId, long lessonId) {
        return events.findByUserIdAndSourceInAndRefIdIn(userId, List.of("LESSON"), List.of(lessonId)).stream()
                .mapToInt(e -> e.getXp()).sum();
    }

    /** XP đã nhận khi luyện xong một bộ thẻ từ lần đầu (FR-LMS-08). */
    @Transactional(readOnly = true)
    public int earnedByFlashcardSet(long userId, long setId) {
        return events.findByUserIdAndSourceInAndRefIdIn(userId, List.of(VOCAB_PRACTICE), List.of(setId)).stream()
                .mapToInt(e -> e.getXp()).sum();
    }

    /** Chèn được dòng mới thì mới cộng, bằng một câu UPDATE nguyên tử. false = đã thưởng việc này rồi. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean grant(long userId, String source, long refId, int amount) {
        return grant(userId, source, refId, amount, null);
    }

    /** Như trên, kèm lượt làm bài sinh ra XP để màn kết quả tra lại được (HV-GAME-01). */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean grant(long userId, String source, long refId, int amount, Long attemptId) {
        if (amount <= 0 || events.insertIfAbsent(userId, source, refId, amount, attemptId) == 0) {
            return false;
        }
        profiles.addXp(userId, amount);
        return true;
    }
}
