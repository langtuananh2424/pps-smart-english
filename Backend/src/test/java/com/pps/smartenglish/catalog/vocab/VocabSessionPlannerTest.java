package com.pps.smartenglish.catalog.vocab;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.pps.smartenglish.catalog.api.AnswerTextMatcher;
import com.pps.smartenglish.catalog.dto.FlashcardDtos.Card;
import com.pps.smartenglish.catalog.dto.VocabDtos.Answer;
import com.pps.smartenglish.catalog.dto.VocabDtos.CardStat;
import com.pps.smartenglish.catalog.dto.VocabDtos.Kind;
import com.pps.smartenglish.catalog.dto.VocabDtos.Option;
import com.pps.smartenglish.catalog.dto.VocabDtos.Question;
import com.pps.smartenglish.catalog.dto.VocabDtos.Word;
import com.pps.smartenglish.shared.error.ApiException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/** FR-LMS-08: luật sinh câu và chấm (vocab-auto-practice-spec.md mục 3, 4, 9). Mỗi luật ngẫu nhiên chạy nhiều hạt giống. */
class VocabSessionPlannerTest {

    private static final int SEEDS = 200;
    private static final Instant T0 = Instant.parse("2026-12-31T00:00:00Z");
    private static final String[] WORDS = {"apple", "river", "chair", "window", "garden", "yellow", "doctor", "winter", "bridge", "pencil", "market", "island"};

    private final AnswerTextMatcher matcher = (given, accepted) -> {
        for (String a : accepted) {
            if (a.equalsIgnoreCase(given.strip())) {
                return true;
            }
        }
        return false;
    };
    private final VocabPracticeProperties props = new VocabPracticeProperties(10, 4, 4, 8, 1, 3, 3, 12);
    private final MatchBuilder match = new MatchBuilder();
    private final VocabSessionPlanner planner = new VocabSessionPlanner(List.of(new MeaningChoiceBuilder(), new ImageChoiceBuilder(), match,
            new ListenChoiceBuilder(), new SpellBuilder(props), new GapBuilder(matcher)), match, props);

    private static Card card(long id, String word, String meaning, String example, Long audio, Long image) {
        return new Card(id, word, null, null, audio, meaning, example, image, null, null);
    }

    private static Card plain(long id, String word, String meaning) {
        return card(id, word, meaning, null, null, null);
    }

    private static List<Card> plainSet(int size) {
        return IntStream.range(0, size).mapToObj(i -> plain(i + 1, WORDS[i], "nghĩa " + i)).toList();
    }

    private static Map<Long, CardStat> stats(List<Card> cards, int correct) {
        return cards.stream().collect(Collectors.toMap(Card::id, c -> new CardStat(correct, true, T0)));
    }

    private List<Question> plan(List<Card> cards, Map<Long, CardStat> stats, int seed) {
        return planner.plan(cards, List.of(), stats, Set.of(), new Random(seed));
    }

    private static List<Kind> kinds(Collection<Question> qs) {
        return qs.stream().map(Question::kind).toList();
    }

    private static Set<Long> asked(Collection<Question> qs) {
        return qs.stream().flatMap(q -> q.words().stream()).map(Word::cardId).collect(Collectors.toSet());
    }

    @Test
    void plainCardsGetMatchAndMeaningThenSpellAfterOneCorrect() {
        var cards = plainSet(10);
        for (int seed = 0; seed < SEEDS; seed++) {
            var first = plan(cards, Map.of(), seed);
            assertEquals(Set.of(Kind.MATCH, Kind.MEANING_CHOICE), new HashSet<>(kinds(first)));
            assertEquals(1, kinds(first).stream().filter(k -> k == Kind.MATCH).count());
            assertEquals(7, first.size());
            assertEquals(10, asked(first).size(), "mỗi từ đúng một lần");
            assertEquals(IntStream.rangeClosed(1, 7).boxed().toList(), first.stream().map(Question::id).toList());
            assertEquals(Set.of(Kind.SPELL), new HashSet<>(kinds(plan(cards, stats(cards, 1), seed))));
        }
        assertFalse(kinds(plan(plainSet(4), Map.of(), 1)).contains(Kind.MATCH), "bộ nhỏ không dùng Nối cặp");
        assertEquals(4, plan(plainSet(4), Map.of(), 1).size());
    }

    @Test
    void imagesAlternateWithMeaningsAsInTheSpecExample() {
        var cards = IntStream.range(0, 10).mapToObj(i -> card(i + 1, WORDS[i], "nghĩa " + i, null, null, 100L + i)).toList();
        for (int seed = 0; seed < SEEDS; seed++) {
            var kinds = kinds(plan(cards, Map.of(), seed));
            assertEquals(Map.of(Kind.MATCH, 1L, Kind.MEANING_CHOICE, 3L, Kind.IMAGE_CHOICE, 3L),
                    kinds.stream().collect(Collectors.groupingBy(k -> k, Collectors.counting())));
            for (int i = 1; i < kinds.size(); i++) {
                assertNotEquals(kinds.get(i - 1), kinds.get(i));
            }
        }
    }

    @Test
    void cardNeverGetsAKindItLacksDataFor() {
        List<Card> cards = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            cards.add(card(i + 1, i == 9 ? "look after" : WORDS[i], "nghĩa " + i, i % 2 == 0 ? "I see " + WORDS[i] + " here." : null,
                    i % 3 == 0 ? 50L + i : null, i < 5 ? 100L + i : null));
        }
        var byId = cards.stream().collect(Collectors.toMap(Card::id, c -> c));
        for (int correct = 0; correct <= 4; correct++) {
            for (int seed = 0; seed < SEEDS; seed++) {
                for (var q : plan(cards, stats(cards, correct), seed)) {
                    var c = byId.get(q.words().getFirst().cardId());
                    switch (q.kind()) {
                        case IMAGE_CHOICE -> {
                            assertTrue(c.imageAssetId() != null);
                            assertTrue(q.options().stream().allMatch(o -> o.imageAssetId() != null));
                        }
                        case LISTEN_CHOICE -> assertEquals(c.audioAssetId(), q.audioAssetId());
                        case GAP -> assertTrue(c.example() != null && !q.sentence().contains(c.word()));
                        case SPELL -> assertFalse(c.word().contains(" "));
                        default -> { }
                    }
                }
            }
        }
    }

    @Test
    void overlappingMeaningsNeverShareAQuestion() {
        var cards = new ArrayList<>(plainSet(8));
        cards.add(plain(21, "big", "to, lớn"));
        cards.add(plain(22, "large", "Lớn"));
        for (int seed = 0; seed < SEEDS; seed++) {
            for (var q : plan(cards, Map.of(), seed)) {
                var texts = q.options().stream().map(Option::text).toList();
                assertFalse(texts.contains("to, lớn") && texts.contains("Lớn"), texts.toString());
            }
        }
        assertFalse(planner.enough(List.of(plain(1, "a", "x"), plain(2, "b", "y"), plain(3, "c", "to, lớn"), plain(4, "d", "lớn"))));
        assertFalse(planner.enough(List.of(plain(1, "a", "x"), plain(2, "b", "y"), plain(3, "c", "z"), plain(4, "C", "t"))), "trùng từ");
        // thẻ nhiều nghĩa đứng đầu không được chặn nhóm hợp lệ phía sau
        assertTrue(planner.enough(List.of(plain(9, "hub", "x, y, z"), plain(1, "a", "x"), plain(2, "b", "y"), plain(3, "c", "z"), plain(4, "d", "t"))));
    }

    @Test
    void manyIdenticalMeaningsStayFast() {
        var cards = IntStream.range(0, 100).mapToObj(i -> plain(i, "w" + i, "nghĩa " + i % 3)).toList();
        org.junit.jupiter.api.Assertions.assertTimeout(java.time.Duration.ofSeconds(2), () -> assertFalse(planner.enough(cards)));
    }

    @Test
    void neighbourCardsAreOnlyDistractors() {
        var cards = List.of(plain(1, "big", "to, lớn"), plain(2, "large", "lớn"), plain(3, "cat", "mèo"), plain(4, "dog", "chó"), plain(5, "sun", "mặt trời"));
        var pool = List.of(plain(31, "moon", "mặt trăng"), plain(32, "star", "sao"));
        for (int seed = 0; seed < SEEDS; seed++) {
            var qs = planner.plan(cards, pool, Map.of(), Set.of(), new Random(seed));
            assertEquals(Set.of(1L, 2L, 3L, 4L, 5L), asked(qs));
        }
    }

    @Test
    void gapNeedsTheExactWord() {
        assertEquals(Optional.empty(), GapBuilder.blank("analyze", "We analyzed it."));
        assertEquals(Optional.empty(), GapBuilder.blank("art", "The party was fun."));
        assertEquals(Optional.empty(), GapBuilder.blank("well", "a well-known man"));
        assertEquals(Optional.empty(), GapBuilder.blank("art", null));
        assertEquals(Optional.of("_____ is long. I like _____!"), GapBuilder.blank("Art", "Art is long. I like art!"));
        assertEquals(Optional.of("I _____ him."), GapBuilder.blank("look  after", "I look after him."));
        assertEquals(Optional.of("Cost: _____."), GapBuilder.blank("$5 (net)", "Cost: $5 (net)."));
    }

    @Test
    void spellAlwaysShufflesAndAcceptsSwappedTwins() {
        var spell = new SpellBuilder(props);
        for (int seed = 0; seed < SEEDS; seed++) {
            for (String word : List.of("eel", "apple", "noon")) {
                var q = spell.build(VocabCard.of(plain(1, word, "x")), List.of(), new Random(seed)).orElseThrow();
                assertNotEquals(word, q.options().stream().map(Option::text).collect(Collectors.joining()));
                assertEquals(Set.of(1L), spell.grade(q, new Answer(null, null, spelled(q, word, false), null)));
                assertEquals(Set.of(1L), spell.grade(q, new Answer(null, null, spelled(q, word, true), null)));
            }
        }
        for (String bad : List.of("aaa", "ab", "look after", "naïve", "extraordinarily")) {
            assertTrue(spell.build(VocabCard.of(plain(1, bad, "x")), List.of(), new Random(1)).isEmpty(), bad);
        }
    }

    /** Thứ tự chữ cái ghép thành word; fromEnd: lấy chữ trùng theo chiều ngược lại. */
    private static List<Integer> spelled(Question q, String word, boolean fromEnd) {
        var left = new ArrayList<>(fromEnd ? q.options().reversed() : q.options());
        List<Integer> order = new ArrayList<>();
        for (char c : word.toCharArray()) {
            var o = left.stream().filter(x -> x.text().equals(String.valueOf(c))).findFirst().orElseThrow();
            left.remove(o);
            order.add(o.id());
        }
        return order;
    }

    @Test
    void wrongWordsComeFirstThenNewThenLeastKnown() {
        var small = new VocabPracticeProperties(1, 4, 4, 8, 1, 3, 3, 12);
        var one = new VocabSessionPlanner(List.of(new MeaningChoiceBuilder(), match, new SpellBuilder(small)), match, small);
        var cards = plainSet(5);
        Map<Long, CardStat> stats = new HashMap<>(Map.of(1L, new CardStat(5, true, T0), 2L, new CardStat(2, true, T0.plusSeconds(9)),
                3L, new CardStat(2, true, T0), 4L, new CardStat(4, false, T0)));
        for (int seed = 0; seed < 50; seed++) {
            assertEquals(Set.of(4L), asked(one.plan(cards, List.of(), stats, Set.of(), new Random(seed))), "sai lần trước");
        }
        stats.put(4L, new CardStat(4, true, T0));
        assertEquals(Set.of(5L), asked(one.plan(cards, List.of(), stats, Set.of(), new Random(1))), "chưa luyện");
        assertEquals(Set.of(5L), asked(one.plan(plainSet(6), List.of(), stats, Set.of(6L), new Random(1))), "chưa nhớ trước đã nhớ");
        stats.put(5L, new CardStat(3, true, T0));
        assertEquals(Set.of(3L), asked(one.plan(cards, List.of(), stats, Set.of(), new Random(1))), "ít đúng nhất, lâu nhất");
    }

    @Test
    void levelThreeUsesGapAndFallsBackWhenDataIsMissing() {
        var cards = new ArrayList<>(plainSet(5));
        cards.set(0, card(1, "apple", "táo", "An apple a day.", null, null));
        var qs = plan(cards, stats(cards, 3), 7);
        assertEquals(1, kinds(qs).stream().filter(k -> k == Kind.GAP).count());
        assertEquals(4, kinds(qs).stream().filter(k -> k == Kind.SPELL).count());
    }

    @Test
    void matchGradesEachWordAndRetriesWrongOnesAsMeaningChoice() {
        var q = plan(plainSet(10), Map.of(), 3).getFirst();
        Map<Integer, Integer> swapped = new HashMap<>(q.key().matches());
        int a = swapped.get(1);
        swapped.put(1, swapped.get(2));
        swapped.put(2, a);
        var correct = planner.grade(q, new Answer(null, swapped, null, null));
        assertEquals(Set.of(q.words().get(2).cardId(), q.words().get(3).cardId()), correct);
        var wrong = q.words().get(0);
        var retry = planner.retry(q, wrong.cardId(), new Random(1)).orElseThrow();
        assertEquals(Kind.MEANING_CHOICE, retry.kind());
        assertEquals(wrong.meaning(), retry.options().get(retry.key().option() - 1).text());
        assertEquals(4, planner.grade(q, new Answer(null, q.key().matches(), null, null)).size());
    }

    @Test
    void sampleShowsEveryKindTheCardsAllow() {
        var cards = IntStream.range(0, 10).mapToObj(i -> card(i + 1, WORDS[i], "nghĩa " + i, "I see " + WORDS[i] + ".", 50L + i, 100L + i)).toList();
        Set<Kind> seen = new HashSet<>();
        for (int seed = 0; seed < SEEDS; seed++) {
            seen.addAll(kinds(planner.sample(cards, List.of(), new Random(seed))));
        }
        assertEquals(Set.of(Kind.values()), seen);
    }

    @Test
    void malformedAnswersAreRejected() {
        var qs = plan(plainSet(10), Map.of(), 3);
        var matchQ = qs.get(0);
        var choice = qs.get(1);
        for (var bad : new Answer[] {null, new Answer(null, null, null, null), new Answer(9, null, null, null), new Answer(1, null, null, "x")}) {
            assertThrows(ApiException.class, () -> planner.grade(choice, bad));
        }
        assertThrows(ApiException.class, () -> planner.grade(matchQ, new Answer(null, Map.of(1, 1), null, null)));
        assertThrows(ApiException.class, () -> planner.grade(matchQ, new Answer(null, Map.of(1, 1, 2, 2, 3, 3, 4, 99), null, null)));
        var spell = plan(plainSet(4), stats(plainSet(4), 1), 1).getFirst();
        assertThrows(ApiException.class, () -> planner.grade(spell, new Answer(null, null, List.of(1, 1, 1, 1, 1, 1), null)));
    }

    @Test
    void listenHidesTheWordAndAvoidsSameSound() {
        var cards = List.of(new Card(1, "sea", null, "siː", 9L, "biển", null, null, null, null),
                new Card(2, "see", null, "siː", null, "nhìn", null, null, null, null), plain(3, "sew", "may"), plain(4, "tea", "trà"), plain(5, "window", "cửa sổ"),
                plain(6, "thunderstorm", "giông"));
        for (int seed = 0; seed < SEEDS; seed++) {
            var q = plan(cards, stats(cards, 1), seed).stream().filter(x -> x.kind() == Kind.LISTEN_CHOICE).findFirst();
            if (q.isPresent()) {
                var texts = q.get().options().stream().map(Option::text).toList();
                assertEquals(null, q.get().word());
                assertFalse(texts.contains("see"));
                assertFalse(texts.contains("thunderstorm"), "ưu tiên từ viết gần giống");
            }
        }
    }
}
