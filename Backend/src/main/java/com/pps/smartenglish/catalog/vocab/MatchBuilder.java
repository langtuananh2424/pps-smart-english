package com.pps.smartenglish.catalog.vocab;

import com.pps.smartenglish.catalog.dto.VocabDtos.Answer;
import com.pps.smartenglish.catalog.dto.VocabDtos.Key;
import com.pps.smartenglish.catalog.dto.VocabDtos.Kind;
import com.pps.smartenglish.catalog.dto.VocabDtos.Option;
import com.pps.smartenglish.catalog.dto.VocabDtos.Question;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.random.RandomGenerator;
import org.springframework.stereotype.Component;

/** Nối cặp: một câu hỏi nhiều từ, mỗi từ tính đúng sai riêng. Planner gọi buildGroup vì cần chọn cả nhóm từ. */
@Component
class MatchBuilder implements VocabTaskBuilder {

    @Override
    public Kind kind() {
        return Kind.MATCH;
    }

    @Override
    public Optional<Question> build(VocabCard card, List<VocabCard> others, RandomGenerator random) {
        return Optional.empty();
    }

    /** Nhóm đầu tiên đủ size từ đôi một khác nghĩa trong danh sách từ của phiên. */
    List<VocabCard> pick(List<VocabCard> words, int size) {
        return Distractors.group(List.of(), words, size, VocabCard::distinctFrom);
    }

    Question buildGroup(List<VocabCard> group, RandomGenerator random) {
        var left = Shuffles.shuffled(group, random);
        var right = Shuffles.shuffled(group, random);
        Map<Integer, Integer> key = new HashMap<>();
        for (int i = 0; i < left.size(); i++) {
            key.put(i + 1, right.indexOf(left.get(i)) + 1);
        }
        return new Question(0, Kind.MATCH, null, left.stream().map(VocabCard::toWord).toList(), null, null, null, null,
                Shuffles.options(left, c -> c.card().word(), c -> null), Shuffles.options(right, c -> c.card().meaning(), c -> null),
                new Key(null, key, null));
    }

    @Override
    public Set<Long> grade(Question question, Answer answer) {
        var given = answer.matches();
        var expected = question.key().matches();
        if (given == null || !given.keySet().equals(expected.keySet())
                || !given.values().stream().allMatch(v -> v != null && expected.containsValue(v))) {
            throw VocabTaskBuilder.invalidAnswer();
        }
        // words cùng thứ tự với items nên mã mục i ứng với từ thứ i
        Set<Long> correct = new HashSet<>();
        for (Option item : question.items()) {
            if (expected.get(item.id()).equals(given.get(item.id()))) {
                correct.add(question.words().get(item.id() - 1).cardId());
            }
        }
        return correct;
    }

    /** Từ nối sai quay lại bằng câu Chọn nghĩa, lựa chọn là chính các nghĩa của câu này. */
    @Override
    public Optional<Question> retry(Question question, long cardId, RandomGenerator random) {
        return question.words().stream().filter(w -> w.cardId() == cardId).findFirst().map(word -> {
            var shuffled = Shuffles.shuffled(question.words(), random);
            return new Question(0, Kind.MEANING_CHOICE, null, List.of(word), word.word(), null, null, null, null,
                    Shuffles.options(shuffled, w -> w.meaning(), w -> null), new Key(shuffled.indexOf(word) + 1, null, null));
        });
    }
}
