package com.pps.smartenglish.exercise.service;

import com.pps.smartenglish.exercise.api.AttemptReader;
import com.pps.smartenglish.exercise.api.TypeCount;
import com.pps.smartenglish.exercise.repository.QuestionBankRepository;
import com.pps.smartenglish.exercise.repository.StudentAnswerRepository;
import com.pps.smartenglish.exercise.repository.StudentAttemptRepository;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

@Component
class AttemptQueries implements AttemptReader {

    private final StudentAttemptRepository attempts;
    private final StudentAnswerRepository answers;
    private final QuestionBankRepository banks;

    AttemptQueries(StudentAttemptRepository attempts, StudentAnswerRepository answers, QuestionBankRepository banks) {
        this.attempts = attempts;
        this.answers = answers;
        this.banks = banks;
    }

    @Override
    public Map<Long, Instant> lastSubmitted(long userId, Collection<Long> bankIds) {
        return toInstants(attempts.lastSubmitted(userId, bankIds));
    }

    @Override
    public Optional<OpenAttempt> openAttempt(long userId, Instant now) {
        return attempts.findFirstByUserIdAndSubmittedAtIsNullOrderByIdDesc(userId)
                .filter(a -> !a.expired(now))
                .flatMap(a -> banks.findById(a.getBankId())
                        .map(b -> new OpenAttempt(a.getId(), b.getId(), b.getTitle(), a.isExtra(), a.remainingSec(now))));
    }

    @Override
    public Map<Long, Instant> lastActivityByCourse(long userId, Collection<Long> courseIds) {
        return toInstants(attempts.lastActivityByCourse(userId, courseIds));
    }

    @Override
    public List<TypeCount> answerCounts(long userId, Collection<Long> courseIds) {
        return answers.typeCounts(userId, courseIds);
    }

    private static Map<Long, Instant> toInstants(List<Object[]> rows) {
        return rows.stream().collect(Collectors.toMap(r -> (Long) r[0], r -> (Instant) r[1]));
    }
}
