package com.pps.smartenglish.catalog.vocab;

import com.pps.smartenglish.catalog.dto.VocabDtos.Answer;
import com.pps.smartenglish.catalog.dto.VocabDtos.Kind;
import com.pps.smartenglish.catalog.dto.VocabDtos.Question;
import com.pps.smartenglish.catalog.dto.VocabDtos.Word;
import com.pps.smartenglish.shared.error.ApiException;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.random.RandomGenerator;
import java.util.stream.Collectors;

/** Strategy: mỗi dạng câu tự biết thẻ nào dùng được, dựng câu và chấm câu. */
interface VocabTaskBuilder {

    Kind kind();

    /** others: thẻ cùng bộ rồi tới thẻ cùng Topic, đã xáo. Rỗng nếu thẻ thiếu dữ liệu hoặc không đủ đáp án nhiễu. Mã câu gán sau. */
    Optional<Question> build(VocabCard card, List<VocabCard> others, RandomGenerator random);

    /** Mã các thẻ trả lời đúng. */
    Set<Long> grade(Question question, Answer answer);

    /** Câu một từ thì hỏi lại nguyên dạng. */
    default Optional<Question> retry(Question question, long cardId, RandomGenerator random) {
        return question.words().stream().anyMatch(w -> w.cardId() == cardId) ? Optional.of(question) : Optional.empty();
    }

    static Set<Long> all(Question question, boolean correct) {
        return correct ? question.words().stream().map(Word::cardId).collect(Collectors.toSet()) : Set.of();
    }

    static ApiException invalidAnswer() {
        return ApiException.invalid("answer", "vocab_answer_invalid");
    }
}
