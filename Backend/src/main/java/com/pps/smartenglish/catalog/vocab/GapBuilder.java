package com.pps.smartenglish.catalog.vocab;

import com.pps.smartenglish.catalog.api.AnswerTextMatcher;
import com.pps.smartenglish.catalog.dto.VocabDtos.Answer;
import com.pps.smartenglish.catalog.dto.VocabDtos.Key;
import com.pps.smartenglish.catalog.dto.VocabDtos.Kind;
import com.pps.smartenglish.catalog.dto.VocabDtos.Question;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.random.RandomGenerator;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/** Điền từ vào câu ví dụ. Không đoán dạng biến đổi: ví dụ dùng "analyzed" thì thẻ "analyze" không có dạng này. */
@Component
class GapBuilder implements VocabTaskBuilder {

    static final String GAP = "_____";
    private static final int MAX_ANSWER = 500;
    /** Ký tự làm cho chỗ khớp chỉ là một phần của từ khác (party, well-known, cat's). */
    private static final String INSIDE_WORD = "[\\p{L}\\p{N}'’-]";

    private final AnswerTextMatcher matcher;

    GapBuilder(AnswerTextMatcher matcher) {
        this.matcher = matcher;
    }

    @Override
    public Kind kind() {
        return Kind.GAP;
    }

    @Override
    public Optional<Question> build(VocabCard card, List<VocabCard> others, RandomGenerator random) {
        return blank(card.card().word(), card.card().example()).map(sentence -> new Question(0, Kind.GAP, null, List.of(card.toWord()), null,
                card.card().meaning(), sentence, null, null, null, new Key(null, null, card.card().word().strip())));
    }

    /** Che mọi chỗ có từ; rỗng nếu ví dụ không chứa đúng từ. */
    static Optional<String> blank(String word, String example) {
        if (example == null || word.isBlank()) {
            return Optional.empty();
        }
        String body = Arrays.stream(word.strip().split("\\s+")).map(Pattern::quote).collect(Collectors.joining("\\s+"));
        var found = Pattern.compile("(?<!" + INSIDE_WORD + ")" + body + "(?!" + INSIDE_WORD + ")",
                Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE).matcher(example);
        return found.find() ? Optional.of(found.replaceAll(GAP)) : Optional.empty();
    }

    @Override
    public Set<Long> grade(Question question, Answer answer) {
        if (answer.text() == null || answer.text().isBlank() || answer.text().length() > MAX_ANSWER) {
            throw VocabTaskBuilder.invalidAnswer();
        }
        return VocabTaskBuilder.all(question, matcher.matches(answer.text(), List.of(question.key().text())));
    }
}
