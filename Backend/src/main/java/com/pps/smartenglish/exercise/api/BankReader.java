package com.pps.smartenglish.exercise.api;

import com.pps.smartenglish.catalog.api.SectionLayout;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public interface BankReader {

    record Bank(Long id, Long topicId, Long lessonId, Long sectionId, int sortOrder, String title, boolean practice)
            implements SectionLayout.Item {
        @Override public Long getId() { return id; }
        @Override public Long getSectionId() { return sectionId; }
        @Override public int getSortOrder() { return sortOrder; }
    }

    record PlacementBank(Long id, String title, String kind) {}

    Map<Long, PlacementBank> placementBanks(Collection<Long> bankIds);

    Optional<PlacementBank> lockPlacementBank(long bankId);

    /** Đề đầu vào đang xuất bản. */
    boolean isPublishedPlacement(long bankId);

    /** Bộ PUBLISHED của khóa học (mọi mode) theo topic, theo id. */
    List<Bank> publishedCourseBanks(Collection<Long> topicIds);

    /** Số câu còn hiệu lực theo bộ. */
    Map<Long, Long> questionCounts(Collection<Long> bankIds);

    /** Id câu WRITING của các bộ, theo thứ tự bộ rồi thứ tự câu. */
    List<Long> writingQuestionIds(Collection<Long> bankIds);

    /** Số câu đang hiển thị của khóa theo dạng; cột correct luôn 0. */
    List<TypeCount> publishedTypeCounts(long courseId);
}
