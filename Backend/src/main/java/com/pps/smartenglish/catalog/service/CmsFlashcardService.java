package com.pps.smartenglish.catalog.service;

import com.pps.smartenglish.catalog.api.FlashcardReader;
import com.pps.smartenglish.catalog.api.VocabPracticeMaker;
import com.pps.smartenglish.catalog.api.VocabQuestionViews;
import com.pps.smartenglish.catalog.dto.FlashcardDtos.Card;
import com.pps.smartenglish.catalog.dto.FlashcardDtos.CardInput;
import com.pps.smartenglish.catalog.dto.FlashcardDtos.GlossarySelection;
import com.pps.smartenglish.catalog.dto.FlashcardDtos.Order;
import com.pps.smartenglish.catalog.dto.FlashcardDtos.SetInput;
import com.pps.smartenglish.catalog.dto.FlashcardDtos.SetView;
import com.pps.smartenglish.catalog.dto.FlashcardDtos.Summary;
import com.pps.smartenglish.catalog.dto.VocabDtos.Outcome;
import com.pps.smartenglish.catalog.dto.VocabDtos.Question;
import com.pps.smartenglish.catalog.dto.VocabDtos.Word;
import com.pps.smartenglish.catalog.dto.VocabViewDtos.QuestionView;
import com.pps.smartenglish.catalog.repository.FlashcardRepository;
import com.pps.smartenglish.catalog.repository.TopicRepository;
import com.pps.smartenglish.shared.audit.AuditRecorder;
import com.pps.smartenglish.shared.error.ApiException;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CmsFlashcardService {

    private final FlashcardRepository cards;
    private final TopicRepository topics;
    private final CmsTopicLayoutService layout;
    private final ContentTreeDeleter deleter;
    private final FlashcardMedia media;
    private final VocabPracticeMaker practice;
    private final VocabQuestionViews questionViews;
    private final JdbcTemplate jdbc;
    private final AuditRecorder audit;
    private final int maxCards;

    CmsFlashcardService(FlashcardRepository cards, TopicRepository topics, CmsTopicLayoutService layout,
                        ContentTreeDeleter deleter, FlashcardMedia media, VocabPracticeMaker practice,
                        VocabQuestionViews questionViews, JdbcTemplate jdbc, AuditRecorder audit,
                        @Value("${app.flashcards.max-cards:100}") int maxCards) {
        if (maxCards < 1) {
            throw new IllegalArgumentException("app.flashcards.max-cards");
        }
        this.cards = cards;
        this.topics = topics;
        this.layout = layout;
        this.deleter = deleter;
        this.media = media;
        this.practice = practice;
        this.questionViews = questionViews;
        this.jdbc = jdbc;
        this.audit = audit;
        this.maxCards = maxCards;
    }

    @Transactional(readOnly = true)
    public SetView get(long id) {
        return withUrls(raw(require(id)));
    }

    @Transactional
    public SetView create(long topicId, SetInput input) {
        lockTopic(topicId);
        String title = required(input.title(), "title", 200);
        if (input.sectionId() == null || !Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS (SELECT 1 FROM topic_sections WHERE id = ? AND topic_id = ?)
                """, Boolean.class, input.sectionId(), topicId))) {
            throw ApiException.invalid("sectionId", "section_id_invalid");
        }
        layout.requireRoomForItem(topicId);
        long id = cards.create(topicId, input.sectionId(), layout.nextSortOrder(topicId), title);
        return change("CREATE", null, id);
    }

    @Transactional
    public SetView rename(long id, SetInput input) {
        var before = raw(edit(id));
        cards.rename(id, required(input.title(), "title", 200));
        return change("UPDATE", before, id);
    }

    @Transactional
    public void delete(long id) {
        lockTopic(require(id).topicId());
        var set = edit(id);
        deleter.delete(ContentRoot.FLASHCARD, id, raw(set));
    }

    @Transactional
    public SetView setPublished(long id, boolean published) {
        var before = raw(edit(id));
        if (published) {
            if (before.cards().isEmpty()) {
                throw ApiException.invalid("cards", "flashcard_set_empty");
            }
            var missing = before.cards().stream().filter(c -> c.meaning() == null || c.meaning().isBlank()).toList();
            if (!missing.isEmpty()) {
                String words = missing.stream().map(Card::word).collect(Collectors.joining(", "));
                throw ApiException.of(HttpStatus.BAD_REQUEST, "flashcard_meaning_required", words)
                        .details(Map.of("cardIds", missing.stream().map(Card::id).toList()));
            }
        }
        cards.setPublished(id, published);
        if (published) {
            cards.completeEligible(id); // người đã lật hết trước khi bộ đổi thẻ
        }
        return change(published ? "PUBLISH" : "UNPUBLISH", before, id);
    }

    /** FR-LMS-08: bật, tắt bài luyện tự sinh của bộ. */
    @Transactional
    public SetView setPracticeEnabled(long id, Boolean enabled) {
        if (enabled == null) {
            throw ApiException.invalid("enabled", "required");
        }
        var before = raw(edit(id));
        if (enabled && !practice.enough(before.cards())) {
            throw ApiException.of(HttpStatus.CONFLICT, "vocab_practice_too_few");
        }
        cards.setPracticeEnabled(id, enabled);
        return change("UPDATE", before, id);
    }

    /** Phiên mẫu kèm đáp án, sinh bằng đúng bộ luật của học viên. Không lưu gì. */
    @Transactional(readOnly = true)
    public List<QuestionView> practicePreview(long id) {
        var set = require(id);
        var own = cards.cards(id);
        if (!practice.enough(own)) {
            return List.of(); // học viên cũng chưa luyện được
        }
        var questions = practice.sample(own, cards.neighbourCards(set.topicId(), id, FlashcardReader.NEIGHBOUR_LIMIT),
                ThreadLocalRandom.current());
        var solved = questions.stream().collect(Collectors.toMap(Question::id, q ->
                new Outcome(null, false, q.words().stream().map(Word::cardId).collect(Collectors.toSet()))));
        return questionViews.questions(questions, solved);
    }

    @Transactional
    public SetView addCard(long id, CardInput input) {
        var before = raw(edit(id));
        requireCapacity(before.cards().size() + 1);
        cards.insertCard(id, validate(input, before.set()), cards.nextCardOrder(id));
        return change("UPDATE", before, id);
    }

    @Transactional
    public SetView updateCard(long id, long cardId, CardInput input) {
        var before = raw(edit(id));
        if (cards.updateCard(id, cardId, validate(input, before.set())) == 0) {
            throw missingCard();
        }
        return change("UPDATE", before, id);
    }

    @Transactional
    public SetView deleteCard(long id, long cardId) {
        var before = raw(edit(id));
        if (before.cards().stream().noneMatch(c -> c.id() == cardId)) {
            throw missingCard();
        }
        if (published(before.set()) && before.cards().size() == 1) {
            throw ApiException.invalid("cards", "flashcard_set_empty");
        }
        cards.deleteCard(id, cardId);
        if (published(before.set())) {
            cards.completeEligible(id);
        }
        return change("UPDATE", before, id);
    }

    @Transactional
    public SetView reorder(long id, Order order) {
        var before = raw(edit(id));
        var expected = before.cards().stream().map(Card::id).collect(Collectors.toSet());
        var ids = order.cardIds();
        if (ids == null || ids.size() != expected.size() || !expected.equals(new HashSet<>(ids))) {
            throw ApiException.of(HttpStatus.CONFLICT, "layout_changed");
        }
        cards.reorder(id, ids);
        return change("UPDATE", before, id);
    }

    @Transactional
    public SetView copyGlossary(long id, GlossarySelection selection) {
        var before = raw(edit(id));
        var ids = selection.glossaryIds();
        if (ids == null || ids.isEmpty() || ids.stream().anyMatch(Objects::isNull)) {
            throw ApiException.invalid("glossaryIds", "flashcard_glossary_invalid");
        }
        requireCapacity(ids.size());
        var uniqueIds = ids.stream().distinct().toList();
        var source = cards.glossary(before.set().topicId(), selection.lessonId(), uniqueIds);
        if (source.size() != uniqueIds.size()) {
            throw ApiException.invalid("glossaryIds", "flashcard_glossary_invalid");
        }
        var present = before.cards().stream().map(c -> key(c.word())).collect(Collectors.toSet());
        var additions = source.stream().filter(c -> present.add(key(c.word()))).toList();
        requireCapacity(before.cards().size() + additions.size());
        int order = cards.nextCardOrder(id);
        for (var card : additions) {
            cards.insertCard(id, validate(card, before.set()), order++);
        }
        return change("UPDATE", before, id);
    }

    private static String key(String word) {
        return word.strip().toLowerCase(Locale.ROOT);
    }

    private CardInput validate(CardInput input, Summary set) {
        String word = required(input.word(), "word", 300);
        String meaning = optional(input.meaning(), "meaning", 4000);
        if (published(set) && meaning == null) {
            throw ApiException.invalid("meaning", "flashcard_meaning_required", word);
        }
        media.requireAudio(input.audioAssetId());
        media.requireImage(input.imageAssetId());
        return new CardInput(word, optional(input.partOfSpeech(), "partOfSpeech", 100),
                optional(input.pronunciation(), "pronunciation", 600), input.audioAssetId(), meaning,
                optional(input.example(), "example", 4000), input.imageAssetId());
    }

    private static boolean published(Summary set) {
        return "PUBLISHED".equals(set.status());
    }

    private static String required(String value, String field, int maxLength) {
        String clean = optional(value, field, maxLength);
        if (clean == null) {
            throw ApiException.invalid(field, "required");
        }
        return clean;
    }

    private static String optional(String value, String field, int maxLength) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String clean = value.strip();
        if (clean.length() > maxLength || clean.indexOf(0) >= 0) {
            throw ApiException.invalid(field, "flashcard_text_invalid", maxLength);
        }
        return clean;
    }

    private void requireCapacity(int size) {
        if (size > maxCards) {
            throw ApiException.invalid("cards", "flashcard_cards_max", maxCards);
        }
    }

    private void lockTopic(long id) {
        topics.lockLayoutVersion(id).orElseThrow(() -> ApiException.of(HttpStatus.NOT_FOUND, "topic_not_found"));
    }

    private Summary require(long id) {
        return cards.find(id).orElseThrow(CmsFlashcardService::missingSet);
    }

    private Summary edit(long id) {
        return cards.lockForEdit(id).orElseThrow(CmsFlashcardService::missingSet);
    }

    private SetView raw(Summary set) {
        return new SetView(set, cards.cards(set.id()), null);
    }

    private SetView withUrls(SetView view) {
        return new SetView(view.set(), media.sign(view.cards()), practice.readiness(view.cards()));
    }

    private SetView change(String action, SetView before, long id) {
        var after = raw(require(id));
        audit.record(action, "FLASHCARD_SET", id, before, after);
        return withUrls(after);
    }

    private static ApiException missingSet() {
        return ApiException.of(HttpStatus.NOT_FOUND, "flashcard_set_not_found");
    }

    private static ApiException missingCard() {
        return ApiException.of(HttpStatus.NOT_FOUND, "flashcard_not_found");
    }
}
