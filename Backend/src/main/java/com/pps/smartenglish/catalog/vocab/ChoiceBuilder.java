package com.pps.smartenglish.catalog.vocab;

import com.pps.smartenglish.catalog.dto.VocabDtos.Answer;
import com.pps.smartenglish.catalog.dto.VocabDtos.Key;
import com.pps.smartenglish.catalog.dto.VocabDtos.Question;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.random.RandomGenerator;

/** Khung chung của các dạng chọn 1 trong 4 (Template Method): lớp con nêu thẻ dùng được, hai thẻ nào không đứng chung và mặt hiện ra. */
abstract class ChoiceBuilder implements VocabTaskBuilder {

    static final int OPTIONS = 4;

    protected abstract boolean usable(VocabCard card);

    protected boolean compatible(VocabCard a, VocabCard b) {
        return a.distinctFrom(b);
    }

    /** Nhỏ hơn là hợp làm đáp án nhiễu hơn. */
    protected int distance(VocabCard card, VocabCard other) {
        return card.samePartOfSpeech(other) ? 0 : 1;
    }

    protected abstract String text(VocabCard card);

    protected Long image(VocabCard card) {
        return null;
    }

    /** Phần đề: từ hiện chữ hay phát audio. */
    protected String shownWord(VocabCard card) {
        return card.card().word();
    }

    protected Long audio(VocabCard card) {
        return null;
    }

    @Override
    public Optional<Question> build(VocabCard card, List<VocabCard> others, RandomGenerator random) {
        if (!usable(card)) {
            return Optional.empty();
        }
        var candidates = others.stream().filter(this::usable).sorted(Comparator.comparingInt(o -> distance(card, o))).toList();
        var group = Distractors.group(List.of(card), candidates, OPTIONS, this::compatible);
        if (group.isEmpty()) {
            return Optional.empty();
        }
        var shuffled = Shuffles.shuffled(group, random);
        return Optional.of(new Question(0, kind(), null, List.of(card.toWord()), shownWord(card), null, null, audio(card), null,
                Shuffles.options(shuffled, this::text, this::image), new Key(shuffled.indexOf(card) + 1, null, null)));
    }

    @Override
    public Set<Long> grade(Question question, Answer answer) {
        if (answer.option() == null || question.options().stream().noneMatch(o -> o.id() == answer.option())) {
            throw VocabTaskBuilder.invalidAnswer();
        }
        return VocabTaskBuilder.all(question, answer.option().equals(question.key().option()));
    }
}
