package com.pps.smartenglish.catalog.vocab;

import com.pps.smartenglish.catalog.dto.VocabDtos.Answer;
import com.pps.smartenglish.catalog.dto.VocabDtos.Key;
import com.pps.smartenglish.catalog.dto.VocabDtos.Kind;
import com.pps.smartenglish.catalog.dto.VocabDtos.Question;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.random.RandomGenerator;
import org.springframework.stereotype.Component;

/** Xếp chữ: nhìn nghĩa, xếp chữ cái thành từ. Chấm theo chữ ghép được nên hai chữ giống nhau đổi chỗ vẫn đúng. */
@Component
class SpellBuilder implements VocabTaskBuilder {

    private final VocabPracticeProperties props;

    SpellBuilder(VocabPracticeProperties props) {
        this.props = props;
    }

    @Override
    public Kind kind() {
        return Kind.SPELL;
    }

    @Override
    public Optional<Question> build(VocabCard card, List<VocabCard> others, RandomGenerator random) {
        String word = card.key();
        if (word.length() < props.spellMinLength() || word.length() > props.spellMaxLength() || !word.matches("[a-z]+")
                || word.chars().distinct().count() < 2) {
            return Optional.empty();
        }
        var letters = Shuffles.shuffled(word.chars().mapToObj(c -> String.valueOf((char) c)).toList(), random);
        if (String.join("", letters).equals(word)) {
            int other = 1;
            while (letters.get(other).equals(letters.get(0))) {
                other++;
            }
            letters.set(0, letters.set(other, letters.get(0)));
        }
        return Optional.of(new Question(0, Kind.SPELL, null, List.of(card.toWord()), null, card.card().meaning(), null, null, null,
                Shuffles.options(letters, l -> l, l -> null), new Key(null, null, word)));
    }

    @Override
    public Set<Long> grade(Question question, Answer answer) {
        var order = answer.order();
        int size = question.options().size();
        if (order == null || order.size() != size || order.stream().anyMatch(i -> i == null || i < 1 || i > size)
                || new HashSet<>(order).size() != size) {
            throw VocabTaskBuilder.invalidAnswer();
        }
        var word = new StringBuilder();
        order.forEach(i -> word.append(question.options().get(i - 1).text()));
        return VocabTaskBuilder.all(question, word.toString().equals(question.key().text()));
    }
}
