package com.pps.smartenglish.catalog.vocab;

import com.pps.smartenglish.catalog.dto.FlashcardDtos.Card;
import com.pps.smartenglish.catalog.dto.VocabDtos.Word;
import java.util.Arrays;
import java.util.Collections;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/** Thẻ kèm dạng chuẩn hóa để so trùng từ, trùng nghĩa. */
record VocabCard(Card card, String key, Set<String> senses) {

    static VocabCard of(Card card) {
        String meaning = normalize(card.meaning());
        Set<String> senses = Arrays.stream(meaning.split("[,;/]")).map(s -> s.strip().replaceAll("\\.+$", ""))
                .filter(s -> !s.isEmpty()).collect(Collectors.toSet());
        return new VocabCard(card, normalize(card.word()), senses.isEmpty() ? Set.of(meaning) : senses);
    }

    Word toWord() {
        return new Word(card.id(), card.word(), card.meaning(), card.example());
    }

    /** Hai thẻ đứng cùng một câu mà không thành hai đáp án đúng: khác từ và không chung nghĩa con nào. */
    boolean distinctFrom(VocabCard other) {
        return !key.equals(other.key) && Collections.disjoint(senses, other.senses);
    }

    boolean samePartOfSpeech(VocabCard other) {
        return card.partOfSpeech() != null && normalize(card.partOfSpeech()).equals(normalize(other.card.partOfSpeech()));
    }

    boolean sameSound(VocabCard other) {
        return Objects.equals(card.audioAssetId(), other.card.audioAssetId()) && card.audioAssetId() != null
                || card.pronunciation() != null && normalize(card.pronunciation()).equals(normalize(other.card.pronunciation()));
    }

    static String normalize(String text) {
        return text == null ? "" : text.strip().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
    }
}
