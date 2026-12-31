package com.pps.smartenglish.exercise.repository;

import com.pps.smartenglish.exercise.domain.QuestionGroup;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.JpaRepository;

public interface QuestionGroupRepository extends JpaRepository<QuestionGroup, Long> {

    List<QuestionGroup> findByBankIdOrderBySortOrderAscIdAsc(Long bankId);

    List<QuestionGroup> findByPartId(Long partId);

    /** Như QuestionRepository.bankIdOf. */
    @Query("select g.bankId from QuestionGroup g where g.id = :id")
    Optional<Long> bankIdOf(@Param("id") Long id);

    /** D-182: khóa dòng khi gắn nhóm vào Phần, để hai PATCH đồng thời không lồng hai cấp. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select g from QuestionGroup g where g.id = :id")
    Optional<QuestionGroup> lockById(@Param("id") Long id);

    boolean existsByPartId(Long partId);

    List<QuestionGroup> findByBankIdAndExternalKeyIn(Long bankId, java.util.Collection<String> keys);

    List<QuestionGroup> findByImportBatchId(Long batchId);
}
