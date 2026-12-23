package com.pps.smartenglish.catalog.port;

import com.pps.smartenglish.catalog.api.SectionLayout;
import java.util.Collection;
import java.util.List;

/** catalog cần bộ câu hỏi của topic nhưng không phụ thuộc ngược lên exercise: exercise cài đặt cổng này. */
public interface TopicBanks {

    /** item: bộ luyện tập của khóa, xếp được vào phần; bộ EXAM thì không. */
    record TopicBank(Long id, Long topicId, Long lessonId, Long sectionId, int sortOrder, String title, String status, String mode,
                     boolean item) implements SectionLayout.Item {
        @Override public Long getId() { return id; }
        @Override public Long getSectionId() { return sectionId; }
        @Override public int getSortOrder() { return sortOrder; }
    }

    /** sectionId null: chưa xếp phần. */
    record Placement(Long bankId, Long sectionId, int sortOrder) {}

    /** Mọi bộ khóa học (kể cả bản nháp) của các topic, theo id. */
    List<TopicBank> courseBanks(Collection<Long> topicIds);

    /** Bộ EXAM của khóa học thuộc đúng topic. */
    boolean isTopicExam(long topicId, long bankId);

    /** Bộ EXAM nằm trong khóa. */
    boolean isCourseExam(long courseId, long bankId);

    /** Ghi section_id, sort_order của nhiều bộ trong topic. */
    void place(long topicId, List<Placement> placements);

    /** Số câu của các bộ đã có dữ liệu học viên. */
    long countUsedQuestions(Collection<Long> bankIds);
}
