package com.pps.smartenglish.catalog.api;

import com.pps.smartenglish.catalog.dto.FlashcardDtos.Card;
import com.pps.smartenglish.catalog.dto.FlashcardDtos.Progress;
import com.pps.smartenglish.catalog.dto.FlashcardDtos.Summary;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** FR-LMS-07: thẻ từ cho lms (học) và home (lộ trình). "Visible" = bộ PUBLISHED có ít nhất một thẻ. */
public interface FlashcardReader {

    /** Bộ visible nằm trong topic, level, khóa đều PUBLISHED. */
    record Place(Summary set, long courseId, long levelId, boolean freeTrial) {}

    /** lock: giữ bộ không đổi tới hết transaction ghi tiến độ. */
    Optional<Place> place(long setId, boolean lock);

    List<Card> signedCards(long setId);

    Progress progress(long setId, long userId);

    boolean containsCard(long setId, long cardId);

    /** flipped chỉ bật thêm; remembered null = giữ nguyên. Tự đánh dấu hoàn thành khi mọi thẻ đã lật. */
    void record(long setId, long userId, long cardId, boolean flipped, Boolean remembered);

    List<Summary> visibleByTopics(Collection<Long> topicIds);

    Map<Long, Integer> cardCounts(Collection<Long> setIds);

    Set<Long> completedSetIds(long userId, Collection<Long> setIds);
}
