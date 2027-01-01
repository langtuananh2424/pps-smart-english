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

    /** Như signedCards nhưng không ký link. */
    List<Card> cards(long setId);

    /** Đủ để lấy đáp án nhiễu mà không đọc cả Topic lớn. */
    int NEIGHBOUR_LIMIT = 300;

    /** FR-LMS-08: thẻ của các bộ visible khác cùng Topic, làm đáp án nhiễu. */
    List<Card> neighbourCards(long topicId, long setId, int limit);

    /** true = lần đầu người này luyện xong bộ. */
    boolean markPracticed(long setId, long userId);

    /** Link ký ngắn hạn theo mã media; file đã mất thì không có trong kết quả. */
    MediaUrls mediaUrls(Collection<Long> audioIds, Collection<Long> imageIds);

    record MediaUrls(Map<Long, String> audio, Map<Long, String> images) {}

    Progress progress(long setId, long userId);

    boolean containsCard(long setId, long cardId);

    /** flipped chỉ bật thêm; remembered null = giữ nguyên. Tự đánh dấu hoàn thành khi mọi thẻ đã lật. */
    void record(long setId, long userId, long cardId, boolean flipped, Boolean remembered);

    List<Summary> visibleByTopics(Collection<Long> topicIds);

    Map<Long, Integer> cardCounts(Collection<Long> setIds);

    Set<Long> completedSetIds(long userId, Collection<Long> setIds);
}
