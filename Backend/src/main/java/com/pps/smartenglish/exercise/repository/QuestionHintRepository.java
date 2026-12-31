package com.pps.smartenglish.exercise.repository;

import com.pps.smartenglish.exercise.domain.QuestionHint;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface QuestionHintRepository extends JpaRepository<QuestionHint, Long> {

    List<QuestionHint> findByQuestionIdOrderBySortOrderAscIdAsc(Long questionId);

    /** Một truy vấn cho cả bank, tránh N+1. */
    List<QuestionHint> findByQuestionIdInOrderBySortOrderAscIdAsc(Collection<Long> questionIds);

    long countByQuestionId(Long questionId);

    /** Như QuestionRepository.bankIdOf. */
    @Query("select q.bankId from QuestionHint h, Question q where q.id = h.questionId and h.id = :id")
    Optional<Long> bankIdOf(@Param("id") Long id);
}
