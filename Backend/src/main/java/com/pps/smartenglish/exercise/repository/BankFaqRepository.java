package com.pps.smartenglish.exercise.repository;

import com.pps.smartenglish.exercise.domain.BankFaq;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BankFaqRepository extends JpaRepository<BankFaq, Long> {

    List<BankFaq> findByBankIdOrderBySortOrderAscIdAsc(Long bankId);

    long countByBankId(Long bankId);

    /** Như QuestionRepository.bankIdOf. */
    @Query("select f.bankId from BankFaq f where f.id = :id")
    Optional<Long> bankIdOf(@Param("id") Long id);
}
