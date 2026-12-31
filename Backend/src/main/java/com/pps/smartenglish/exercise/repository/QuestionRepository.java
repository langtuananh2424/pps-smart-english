package com.pps.smartenglish.exercise.repository;

import com.pps.smartenglish.exercise.domain.Question;
import com.pps.smartenglish.exercise.dto.QuestionBankSkillCount;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface QuestionRepository extends JpaRepository<Question, Long> {

    /** Mọi câu của bộ, kể cả câu đã lưu trữ (dùng cho lịch sử làm bài). */
    List<Question> findByBankIdOrderBySortOrderAscIdAsc(Long bankId);

    /** Câu còn hiệu lực: đường cho lượt làm mới và màn soạn (D-138: câu archived_at bị ẩn). */
    @Query("select q from Question q where q.bankId = :bankId and q.archivedAt is null order by q.sortOrder, q.id")
    List<Question> findActiveByBankId(@Param("bankId") Long bankId);

    /** Chỉ lấy bankId để khóa bộ TRƯỚC khi nạp entity (nạp trước thì người chờ khóa ghi đè bằng bản cũ). */
    @Query("select q.bankId from Question q where q.id = :id")
    Optional<Long> bankIdOf(@Param("id") Long id);

    /** Trong ids, câu còn tồn tại và chưa lưu trữ (D-270). */
    @Query("select q.id from Question q where q.id in :ids and q.archivedAt is null")
    List<Long> findActiveIds(@Param("ids") Collection<Long> ids);

    /** Khóa dòng câu hỏi để đếm + chèn gợi ý của cùng một câu chạy tuần tự. Rỗng nếu không có câu. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select q.id from Question q where q.id = :id")
    List<Long> lockById(@Param("id") Long id);

    /** Id câu WRITING của các bộ, theo thứ tự bộ rồi thứ tự câu. */
    @Query("select q.id from Question q where q.bankId in :bankIds and q.type = 'WRITING' and q.archivedAt is null "
            + "order by q.bankId, q.sortOrder, q.id")
    List<Long> findWritingIds(@Param("bankIds") Collection<Long> bankIds);

    /** Kể cả câu lưu trữ: còn dòng nào thì bộ chưa xóa được. */
    boolean existsByBankId(Long bankId);

    boolean existsByGroupId(Long groupId);

    /** Câu còn hiệu lực của nhóm (kiểm chéo layout). */
    List<Question> findByGroupIdAndArchivedAtIsNull(Long groupId);

    /** Chỉ đếm câu còn hiệu lực (chưa lưu trữ). */
    @Query("select count(q) from Question q where q.bankId = :bankId and q.archivedAt is null")
    long countByBankId(@Param("bankId") Long bankId);

    @Query("""
            select new com.pps.smartenglish.exercise.dto.QuestionBankSkillCount(q.bankId, q.skill, count(q))
            from Question q where q.bankId in :bankIds and q.archivedAt is null group by q.bankId, q.skill
            """)
    List<QuestionBankSkillCount> countActiveByBankAndSkill(@Param("bankIds") List<Long> bankIds);

    /** Số câu còn hiệu lực của một dạng trong bộ (luật bộ phản xạ nói, D-183). */
    @Query("select count(q) from Question q where q.bankId = :bankId and q.type = :type and q.archivedAt is null")
    long countByBankIdAndType(@Param("bankId") Long bankId, @Param("type") String type); // type lưu dạng chuỗi trong Question

    /** [bankId, số câu còn hiệu lực] cho nhiều bộ trong một truy vấn (danh sách CMS). */
    @Query("select q.bankId, count(q) from Question q where q.bankId in :bankIds and q.archivedAt is null group by q.bankId")
    List<Object[]> countByBankIds(@Param("bankIds") Collection<Long> bankIds);

    /** Thứ tự lớn nhất đang dùng trong bộ (0 nếu rỗng): lô nhập nối tiếp phía sau. */
    @Query("select coalesce(max(q.sortOrder), 0) from Question q where q.bankId = :bankId")
    int maxSortOrder(@Param("bankId") Long bankId);

    List<Question> findByImportBatchId(Long batchId);

    /** Mọi câu (kể cả đã lưu trữ) thuộc các nhóm: kiểm "nhóm có câu đã dùng" trước khi đổi bài đọc, audio, bố cục. */
    @Query("select q.id from Question q where q.groupId in :groupIds")
    List<Long> findIdsByGroupIdIn(@Param("groupIds") Collection<Long> groupIds);

    /** Câu còn hiệu lực chưa có dấu vân tay (soạn trước #70): điền lười khi so trùng. */
    @Query("select q from Question q where q.bankId in :bankIds and q.promptHash is null and q.archivedAt is null order by q.id")
    List<Question> findUnhashed(@Param("bankIds") Collection<Long> bankIds, Pageable page);

    @Query("select q from Question q where q.bankId in :bankIds and q.promptHash in :hashes and q.archivedAt is null order by q.id")
    List<Question> findByHashes(@Param("bankIds") Collection<Long> bankIds, @Param("hashes") Collection<String> hashes);

    /**
     * Trong ids, câu đã có người dùng tham chiếu (lượt làm, phiên viết/nói, bài giao, lần chấm lại, lần kiểm tra, danh sách luyện thêm,
     * lượt xem script): xóa hoặc đổi dạng sẽ mất lịch sử. Điều kiện ở QuestionUsage, dùng chung cho hoàn tác lô, nhập lại, CMS và chặn xóa nhánh; gồm mọi bảng
     * có khóa ngoại tới questions (trừ bảng con xóa cascade). ids rỗng thì không gọi.
     */
    @Query(value = "select q.id from questions q where q.id in (:ids) and " + QuestionUsage.USED, nativeQuery = true)
    List<Long> usedQuestionIds(@Param("ids") Collection<Long> ids);

    /** Câu của bộ theo khóa ổn định (nhập lại cập nhật); kể cả câu đã lưu trữ vì khóa duy nhất trong bộ. */
    List<Question> findByBankIdAndExternalKeyIn(Long bankId, Collection<String> keys);

    /** Số câu đang hiển thị (bộ, topic, level đều PUBLISHED) theo dạng. */
    @Query("""
            select new com.pps.smartenglish.exercise.api.TypeCount(lv.courseId, q.type, q.variant, count(q), 0L)
            from Question q, QuestionBank b, Topic tp, CourseLevel lv
            where b.id = q.bankId and b.mode = 'PRACTICE' and b.purpose = 'COURSE' and b.status = 'PUBLISHED'
              and tp.id = b.topicId and tp.status = 'PUBLISHED' and lv.id = tp.levelId and lv.status = 'PUBLISHED'
              and lv.courseId = :courseId
            group by lv.courseId, q.type, q.variant
            """)
    List<com.pps.smartenglish.exercise.api.TypeCount> publishedTypeCounts(@Param("courseId") Long courseId);
}
