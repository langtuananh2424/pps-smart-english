package com.pps.smartenglish.catalog.service;

import com.pps.smartenglish.catalog.api.FlashcardReader;
import com.pps.smartenglish.catalog.dto.FlashcardDtos.Card;
import com.pps.smartenglish.catalog.dto.FlashcardDtos.Progress;
import com.pps.smartenglish.catalog.dto.FlashcardDtos.Summary;
import com.pps.smartenglish.catalog.repository.FlashcardRepository;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.springframework.stereotype.Component;

@Component
class FlashcardQueries implements FlashcardReader {

    private final FlashcardRepository cards;
    private final FlashcardMedia media;

    FlashcardQueries(FlashcardRepository cards, FlashcardMedia media) {
        this.cards = cards;
        this.media = media;
    }

    @Override
    public Optional<Place> place(long setId, boolean lock) {
        return cards.findPublished(setId, lock).flatMap(cards::place);
    }

    @Override
    public List<Card> signedCards(long setId) {
        return media.sign(cards.cards(setId));
    }

    @Override
    public List<Card> cards(long setId) {
        return cards.cards(setId);
    }

    @Override
    public List<Card> neighbourCards(long topicId, long setId, int limit) {
        return cards.neighbourCards(topicId, setId, limit);
    }

    @Override
    public boolean markPracticed(long setId, long userId) {
        return cards.markPracticed(setId, userId);
    }

    @Override
    public MediaUrls mediaUrls(Collection<Long> audioIds, Collection<Long> imageIds) {
        return media.urls(audioIds, imageIds);
    }

    @Override
    public Progress progress(long setId, long userId) {
        return cards.progress(setId, userId);
    }

    @Override
    public boolean containsCard(long setId, long cardId) {
        return cards.containsCard(setId, cardId);
    }

    @Override
    public void record(long setId, long userId, long cardId, boolean flipped, Boolean remembered) {
        cards.record(setId, userId, cardId, flipped, remembered);
    }

    @Override
    public List<Summary> visibleByTopics(Collection<Long> topicIds) {
        return cards.byTopics(topicIds, true);
    }

    @Override
    public Map<Long, Integer> cardCounts(Collection<Long> setIds) {
        return cards.cardCounts(setIds);
    }

    @Override
    public Set<Long> completedSetIds(long userId, Collection<Long> setIds) {
        return cards.completedSetIds(userId, setIds);
    }
}
