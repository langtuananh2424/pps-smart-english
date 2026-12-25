package com.pps.smartenglish.exercise.service;

import com.pps.smartenglish.exercise.api.BankReader;
import com.pps.smartenglish.exercise.api.TypeCount;
import com.pps.smartenglish.exercise.domain.QuestionBank;
import com.pps.smartenglish.exercise.repository.QuestionBankRepository;
import com.pps.smartenglish.exercise.repository.QuestionRepository;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

@Component
class BankQueries implements BankReader {

    private final QuestionBankRepository banks;
    private final QuestionRepository questions;

    BankQueries(QuestionBankRepository banks, QuestionRepository questions) {
        this.banks = banks;
        this.questions = questions;
    }

    @Override
    public Map<Long, PlacementBank> placementBanks(Collection<Long> bankIds) {
        return banks.findAllById(bankIds).stream().filter(b -> QuestionBank.PLACEMENT.equals(b.getPurpose()))
                .collect(Collectors.toMap(QuestionBank::getId, b -> new PlacementBank(b.getId(), b.getTitle(), b.getPlacementKind())));
    }

    @Override
    public Optional<PlacementBank> lockPlacementBank(long bankId) {
        if (banks.lockById(bankId).isEmpty()) {
            return Optional.empty();
        }
        return Optional.ofNullable(placementBanks(List.of(bankId)).get(bankId));
    }

    @Override
    public boolean isPublishedPlacement(long bankId) {
        return banks.findById(bankId).filter(b -> b.isPlacement() && QuestionBank.PUBLISHED.equals(b.getStatus())).isPresent();
    }

    @Override
    public List<Bank> publishedCourseBanks(Collection<Long> topicIds) {
        return banks.findByTopicIdInAndStatusAndPurposeOrderByIdAsc(topicIds, QuestionBank.PUBLISHED, QuestionBank.COURSE).stream()
                .map(b -> new Bank(b.getId(), b.getTopicId(), b.getLessonId(), b.getSectionId(), b.getSortOrder(), b.getTitle(),
                        QuestionBank.PRACTICE.equals(b.getMode()))).toList();
    }

    @Override
    public Map<Long, Long> questionCounts(Collection<Long> bankIds) {
        return questions.countByBankIds(bankIds).stream().collect(Collectors.toMap(r -> (Long) r[0], r -> (Long) r[1]));
    }

    @Override
    public List<Long> writingQuestionIds(Collection<Long> bankIds) {
        return questions.findWritingIds(bankIds);
    }

    @Override
    public List<TypeCount> publishedTypeCounts(long courseId) {
        return questions.publishedTypeCounts(courseId);
    }
}
