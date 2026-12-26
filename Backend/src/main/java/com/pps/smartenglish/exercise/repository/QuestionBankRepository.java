package com.pps.smartenglish.exercise.repository;

import com.pps.smartenglish.exercise.domain.QuestionBank;
import com.pps.smartenglish.exercise.dto.BankInfo;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface QuestionBankRepository extends JpaRepository<QuestionBank, Long> {

    String PROTECTED_EXAM = """
            (b.purpose = 'PLACEMENT' or (b.purpose = 'COURSE' and b.mode = 'EXAM')
              or exists (select 1 from courses ex where ex.exam_bank_id = b.id)
              or exists (select 1 from topics ex where ex.chapter_test_bank_id = b.id))
            """;
    String CMS_SCOPE = " and b.purpose <> 'EXTRA' and ((:manage and " + PROTECTED_EXAM
            + ") or (:content and not " + PROTECTED_EXAM + "))";

    @Query(value = "select b.* from question_banks b where b.id = :id" + CMS_SCOPE, nativeQuery = true)
    Optional<QuestionBank> findCmsBank(@Param("id") long id, @Param("content") boolean content, @Param("manage") boolean manage);

    @Query(value = "select b.id from question_banks b where b.id in (:ids)" + CMS_SCOPE, nativeQuery = true)
    List<Long> findCmsIds(@Param("ids") Collection<Long> ids, @Param("content") boolean content, @Param("manage") boolean manage);

    /** Khóa dòng bộ câu hỏi để đếm + chèn hỏi đáp của cùng một bộ chạy tuần tự. Rỗng nếu không có bộ. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select b.id from QuestionBank b where b.id = :id")
    List<Long> lockById(@Param("id") Long id);

    /** CMS: mọi trạng thái. */
    List<QuestionBank> findByTopicIdOrderByIdAsc(Long topicId);

    List<QuestionBank> findByPurposeOrderByIdAsc(String purpose);

    /** Bộ của khóa học (không PLACEMENT) theo topic và trạng thái; người gọi tự lọc theo mode. */
    List<QuestionBank> findByTopicIdInAndStatusAndPurposeOrderByIdAsc(Collection<Long> topicIds, String status, String purpose);

    /** CMS: mọi bộ khóa học (kể cả bản nháp) của nhiều topic để dựng cây nội dung trong một truy vấn. */
    List<QuestionBank> findByTopicIdInAndPurposeOrderByIdAsc(Collection<Long> topicIds, String purpose);

    List<QuestionBank> findAllByPurposeAndStatusOrderByIdAsc(String purpose, String status);

    @Query("""
            select new com.pps.smartenglish.exercise.dto.BankInfo(b.id, b.title, b.lessonId, b.trial, t.freeTrial, lv.id,
                   b.timeLimitSec, b.mode, t.id)
            from QuestionBank b, Topic t, CourseLevel lv, Course c
            where b.id = :id and b.status = 'PUBLISHED'
              and t.id = b.topicId and t.status = 'PUBLISHED'
              and lv.id = t.levelId and lv.status = 'PUBLISHED'
              and c.id = lv.courseId and c.status = 'PUBLISHED'
              and (b.lessonId is null or exists (select 1 from Lesson l where l.id = b.lessonId and l.status = 'PUBLISHED'))
            """)
    Optional<BankInfo> findInfo(@Param("id") Long id);

    /** D-187: đề luyện tập đã xuất bản, dựng BankInfo không có topic/level (quyền xét riêng theo các khóa gắn). */
    default Optional<BankInfo> findPracticeSetInfo(Long id) {
        return findById(id).filter(b -> b.isPracticeSet() && QuestionBank.PUBLISHED.equals(b.getStatus()))
                .map(b -> new BankInfo(b.getId(), b.getTitle(), b.getLessonId(), b.isTrial(), false, null, b.getTimeLimitSec(), b.getMode(), null));
    }

    /** D-58: kỹ năng của topic chứa bộ; rỗng khi topic không gắn kỹ năng. */
    @Query("select t.skill from QuestionBank b, Topic t where b.id = :id and t.id = b.topicId")
    Optional<com.pps.smartenglish.catalog.domain.TopicSkill> findSkill(@Param("id") Long id);

    /** D-161: bộ thuộc khóa IELTS; rỗng khi bộ không nằm trong khóa (đề đầu vào). */
    @Query("""
            select c.ielts from QuestionBank b, Topic t, CourseLevel lv, Course c
            where b.id = :id and t.id = b.topicId and lv.id = t.levelId and c.id = lv.courseId
            """)
    Optional<Boolean> findIelts(@Param("id") Long id);

    /** D-161: [bankId, skill, ielts] cho CMS, một truy vấn cho cả danh sách. */
    @Query("""
            select b.id, t.skill, c.ielts from QuestionBank b, Topic t, CourseLevel lv, Course c
            where b.id in :ids and t.id = b.topicId and lv.id = t.levelId and c.id = lv.courseId
            """)
    List<Object[]> findSkillAndIelts(@Param("ids") java.util.Collection<Long> ids);

    /** Tên khóa học chứa bộ câu hỏi, đưa vào prompt chấm viết để model chấm theo mục tiêu của khóa. */
    @Query("""
            select c.title from QuestionBank b, Topic t, CourseLevel lv, Course c
            where b.id = :id and t.id = b.topicId and lv.id = t.levelId and c.id = lv.courseId
            """)
    Optional<String> findCourseTitle(@Param("id") Long id);

    /** Khóa chứa bộ câu hỏi, để chọn lượt AI định kỳ của khóa đó (D-47). */
    @Query("""
            select c.id from QuestionBank b, Topic t, CourseLevel lv, Course c
            where b.id = :id and t.id = b.topicId and lv.id = t.levelId and c.id = lv.courseId
            """)
    Optional<Long> findCourseId(@Param("id") Long id);
}
