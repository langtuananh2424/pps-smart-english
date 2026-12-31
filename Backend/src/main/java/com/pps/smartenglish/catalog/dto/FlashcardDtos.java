package com.pps.smartenglish.catalog.dto;

import com.pps.smartenglish.catalog.api.SectionLayout;
import java.time.Instant;
import java.util.List;

public final class FlashcardDtos {

    private FlashcardDtos() {}

    public record Summary(Long id, Long topicId, Long sectionId, int sortOrder, String title, String status, boolean practiceEnabled)
            implements SectionLayout.Item {
        @Override public Long getId() { return id; }
        @Override public Long getSectionId() { return sectionId; }
        @Override public int getSortOrder() { return sortOrder; }
    }

    public record SetInput(String title, Long sectionId) {}

    public record CardInput(String word, String partOfSpeech, String pronunciation, Long audioAssetId,
                            String meaning, String example, Long imageAssetId) {}

    public record Card(long id, String word, String partOfSpeech, String pronunciation, Long audioAssetId,
                       String meaning, String example, Long imageAssetId, String audioUrl, String imageUrl) {}

    public record SetView(Summary set, List<Card> cards) {}

    public record Order(List<Long> cardIds) {}

    public record GlossarySelection(long lessonId, List<Long> glossaryIds) {}

    public record CardAction(Boolean flipped, Boolean remembered) {}

    public record Progress(List<Long> flippedCardIds, List<Long> rememberedCardIds, Instant completedAt) {}

    /** FR-LMS-08. available: đủ điều kiện luyện; openSession: đang có phiên dở để làm tiếp. */
    public record Practice(boolean available, boolean openSession) {}

    public record StudyView(long courseId, Summary set, List<Card> cards, Progress progress, Practice practice) {}
}
