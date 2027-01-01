package com.pps.smartenglish.catalog.vocab;

import com.pps.smartenglish.catalog.api.VocabPracticeMaker;
import com.pps.smartenglish.catalog.dto.FlashcardDtos.Card;
import com.pps.smartenglish.catalog.dto.VocabDtos.Answer;
import com.pps.smartenglish.catalog.dto.VocabDtos.CardStat;
import com.pps.smartenglish.catalog.dto.VocabDtos.Kind;
import com.pps.smartenglish.catalog.dto.VocabDtos.Question;
import com.pps.smartenglish.catalog.dto.VocabViewDtos.Readiness;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import java.util.random.RandomGenerator;
import java.util.stream.Stream;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Component;

/** Chọn từ và dạng câu cho một phiên (vocab-auto-practice-spec.md mục 3, 4). */
@Component
@EnableConfigurationProperties(VocabPracticeProperties.class)
class VocabSessionPlanner implements VocabPracticeMaker {

    private final Map<Kind, VocabTaskBuilder> builders = new EnumMap<>(Kind.class);
    private final MatchBuilder match;
    private final VocabPracticeProperties props;

    VocabSessionPlanner(List<VocabTaskBuilder> builders, MatchBuilder match, VocabPracticeProperties props) {
        builders.forEach(b -> this.builders.put(b.kind(), b));
        this.match = match;
        this.props = props;
    }

    @Override
    public boolean enough(List<Card> cards) {
        return !match.pick(withMeaning(cards).stream().map(VocabCard::of).toList(), props.minCards()).isEmpty();
    }

    @Override
    public Readiness readiness(List<Card> cards) {
        var badExamples = cards.stream().filter(c -> c.example() != null && GapBuilder.blank(c.word(), c.example()).isEmpty())
                .map(Card::id).toList();
        return new Readiness(enough(cards), props.minCards(), count(cards, c -> c.imageAssetId() != null),
                count(cards, c -> c.audioAssetId() != null), count(cards, c -> c.example() != null) - badExamples.size(), badExamples);
    }

    @Override
    public List<Question> sample(List<Card> cards, List<Card> pool, RandomGenerator random) {
        int[] levels = {0, props.level2After(), props.level3After()};
        Map<Long, CardStat> stats = new HashMap<>();
        cards.forEach(c -> stats.put(c.id(), new CardStat(levels[random.nextInt(levels.length)], random.nextBoolean(), Instant.EPOCH)));
        return plan(cards, pool, stats, Set.of(), random);
    }

    private static int count(List<Card> cards, Predicate<Card> test) {
        return (int) cards.stream().filter(test).count();
    }

    /** Bộ nháp có thể còn thẻ chưa nhập nghĩa. */
    private static List<Card> withMeaning(List<Card> cards) {
        return cards.stream().filter(c -> c.meaning() != null && !c.meaning().isBlank()).toList();
    }

    @Override
    public List<Question> plan(List<Card> cards, List<Card> pool, Map<Long, CardStat> stats, Set<Long> remembered, RandomGenerator random) {
        var own = Shuffles.shuffled(withMeaning(cards), random).stream().map(VocabCard::of).toList(); // xáo trước, sắp ổn định sau: cùng ưu tiên thì ngẫu nhiên
        var others = Stream.concat(own.stream(), Shuffles.shuffled(pool, random).stream().map(VocabCard::of)).toList();
        var words = new ArrayList<>(own.stream().sorted(priority(stats, remembered)).limit(props.wordsPerSession()).toList());

        List<Question> out = new ArrayList<>();
        if (words.size() >= props.matchMinWords()) {
            var group = match.pick(words.stream().filter(w -> level(w, stats) == 1).toList(), props.matchPairs());
            if (!group.isEmpty()) {
                out.add(match.buildGroup(group, random).numbered(1, null));
                words.removeAll(group);
            }
        }
        Map<Kind, Integer> used = new EnumMap<>(Kind.class);
        for (var word : words) {
            Kind previous = out.isEmpty() ? null : out.getLast().kind();
            question(word, level(word, stats), others, used, previous, random).ifPresent(q -> {
                used.merge(q.kind(), 1, Integer::sum);
                out.add(q.numbered(out.size() + 1, null));
            });
        }
        return out;
    }

    @Override
    public Set<Long> grade(Question question, Answer answer) {
        if (answer == null || answer.ambiguous()) {
            throw VocabTaskBuilder.invalidAnswer();
        }
        return builders.get(question.kind()).grade(question, answer);
    }

    @Override
    public Optional<Question> retry(Question question, long cardId, RandomGenerator random) {
        return builders.get(question.kind()).retry(question, cardId, random);
    }

    /** Dạng của bậc hiện tại, hết cách thì lùi bậc. Trong một bậc: tránh lặp dạng vừa hỏi, rồi tới dạng ít dùng nhất trong phiên. */
    private Optional<Question> question(VocabCard word, int level, List<VocabCard> others, Map<Kind, Integer> used, Kind previous,
                                        RandomGenerator random) {
        var candidates = others.stream().filter(o -> o != word).toList();
        for (int l = level; l >= 1; l--) {
            int current = l;
            var best = Shuffles.shuffled(builders.values(), random).stream().filter(b -> b.kind().level() == current)
                    .sorted(Comparator.<VocabTaskBuilder>comparingInt(b -> b.kind() == previous ? 1 : 0)
                            .thenComparingInt(b -> used.getOrDefault(b.kind(), 0)))
                    .map(b -> b.build(word, candidates, random)).flatMap(Optional::stream).findFirst();
            if (best.isPresent()) {
                return best;
            }
        }
        return Optional.empty();
    }

    private int level(VocabCard word, Map<Long, CardStat> stats) {
        var stat = stats.get(word.card().id());
        int correct = stat == null ? 0 : stat.correctCount();
        return correct >= props.level3After() ? 3 : correct >= props.level2After() ? 2 : 1;
    }

    /** Sai lần trước, rồi chưa luyện (chưa nhớ trước), rồi ít lần đúng nhất, rồi lâu chưa luyện nhất. */
    private static Comparator<VocabCard> priority(Map<Long, CardStat> stats, Set<Long> remembered) {
        return Comparator.<VocabCard>comparingInt(w -> {
            var stat = stats.get(w.card().id());
            if (stat == null) {
                return remembered.contains(w.card().id()) ? 2 : 1;
            }
            return stat.lastCorrect() ? 3 : 0;
        }).thenComparingInt(w -> stats.containsKey(w.card().id()) ? stats.get(w.card().id()).correctCount() : 0)
                .thenComparing(w -> stats.containsKey(w.card().id()) ? stats.get(w.card().id()).lastPracticedAt() : Instant.EPOCH);
    }
}
