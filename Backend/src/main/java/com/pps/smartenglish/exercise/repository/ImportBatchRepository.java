package com.pps.smartenglish.exercise.repository;

import com.pps.smartenglish.exercise.domain.ImportBatch;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ImportBatchRepository extends JpaRepository<ImportBatch, Long> {

    /** Mới nhất trước; lịch sử nhập của một bộ. */
    List<ImportBatch> findTop50ByBankIdOrderByIdDesc(Long bankId);

    /** Khóa dòng lô để hai lần hoàn tác đồng thời chạy tuần tự (lần sau thấy đã hoàn tác). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from ImportBatch b where b.id = :id")
    Optional<ImportBatch> lockById(@Param("id") Long id);

    /**
     * Lô mới nhất sau lô này, chưa hoàn tác, đã cập nhật câu hoặc nhóm mà lô này tạo hay cập nhật. Ảnh chụp của lô sau chứa nội dung
     * của lô này, nên hoàn tác sai thứ tự sẽ làm nội dung đã bỏ sống lại.
     */
    @Query(value = """
            select b.* from import_batches b
            where b.bank_id = :bankId and b.id > :id and b.status = 'APPLIED' and exists (
                select 1 from import_batch_snapshots s where s.batch_id = b.id and (
                    exists (select 1 from import_batch_snapshots m where m.batch_id = :id and m.entity = s.entity and m.entity_id = s.entity_id)
                    or (s.entity = 'QUESTION' and exists (select 1 from questions q where q.id = s.entity_id and q.import_batch_id = :id))
                    or (s.entity = 'GROUP' and exists (select 1 from question_groups g where g.id = s.entity_id and g.import_batch_id = :id))))
            order by b.id desc limit 1
            """, nativeQuery = true)
    Optional<ImportBatch> findNewestDependent(@Param("bankId") Long bankId, @Param("id") Long id);
}
