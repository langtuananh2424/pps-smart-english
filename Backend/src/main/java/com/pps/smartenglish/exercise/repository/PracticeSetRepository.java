package com.pps.smartenglish.exercise.repository;

import com.pps.smartenglish.exercise.domain.QuestionBank;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** D-187: truy vấn của đề luyện tập (bảng practice_set_courses/topics, danh sách CMS và danh sách học viên). Mượn QuestionBank làm kiểu gốc. */
public interface PracticeSetRepository extends Repository<QuestionBank, Long> {

    /** Bộ lọc danh sách CMS, dùng chung cho danh sách và đếm tổng. */
    String LIST_FILTER = """
            b.purpose = 'PRACTICE_SET'
              and (cast(:status as varchar) is null or b.status = cast(:status as varchar))
              and (cast(:skill as varchar) is null or b.skill = cast(:skill as varchar))
              and (:q = '' or lower(b.title) like :q escape '!')
              and (cast(:courseId as bigint) is null
                   or exists (select 1 from practice_set_courses pc where pc.bank_id = b.id and pc.course_id = cast(:courseId as bigint)))
            """;

    @Query(value = "select course_id from practice_set_courses where bank_id = :id order by course_id", nativeQuery = true)
    List<Long> courseIds(@Param("id") long id);

    @Query(value = "select topic_id from practice_set_topics where bank_id = :id order by topic_id", nativeQuery = true)
    List<Long> topicIds(@Param("id") long id);

    @Modifying
    @Query(value = "delete from practice_set_courses where bank_id = :id", nativeQuery = true)
    void clearCourses(@Param("id") long id);

    @Modifying
    @Query(value = "delete from practice_set_topics where bank_id = :id", nativeQuery = true)
    void clearTopics(@Param("id") long id);

    @Modifying
    @Query(value = "insert into practice_set_courses (bank_id, course_id) values (:id, :courseId)", nativeQuery = true)
    void addCourse(@Param("id") long id, @Param("courseId") long courseId);

    @Modifying
    @Query(value = "insert into practice_set_topics (bank_id, topic_id) values (:id, :topicId)", nativeQuery = true)
    void addTopic(@Param("id") long id, @Param("topicId") long topicId);

    /** [bankId, số khóa] cho danh sách CMS. */
    @Query(value = "select bank_id, count(*) from practice_set_courses where bank_id in :ids group by bank_id", nativeQuery = true)
    List<Object[]> courseCounts(@Param("ids") Collection<Long> ids);

    @Query(value = "select bank_id, count(*) from practice_set_topics where bank_id in :ids group by bank_id", nativeQuery = true)
    List<Object[]> topicCounts(@Param("ids") Collection<Long> ids);

    /** Danh sách CMS, mới nhất trước; tham số null = không lọc. q là mẫu LIKE đã escape bằng '!' ('' = không lọc). */
    @Query(value = "select b.id from question_banks b where " + LIST_FILTER + " and b.id < :before order by b.id desc limit :size offset :skip",
            nativeQuery = true)
    List<Long> search(@Param("q") String q, @Param("skill") String skill, @Param("courseId") Long courseId, @Param("status") String status,
                      @Param("before") long before, @Param("size") int size, @Param("skip") int skip);

    @Query(value = "select count(*) from question_banks b where " + LIST_FILTER, nativeQuery = true)
    long countSearch(@Param("q") String q, @Param("skill") String skill, @Param("courseId") Long courseId, @Param("status") String status);

    /** [topicId, title, courseId, levelTitle] */
    @Query("select t.id, t.title, lv.courseId, lv.title from Topic t, CourseLevel lv where t.id in :ids and lv.id = t.levelId order by lv.courseId, t.id")
    List<Object[]> topicRows(@Param("ids") Collection<Long> ids);

    /** Trong các topic được hỏi, những topic thuộc một trong các khóa. */
    @Query("select t.id from Topic t, CourseLevel lv where t.id in :ids and lv.id = t.levelId and lv.courseId in :courseIds")
    List<Long> topicsInCourses(@Param("ids") Collection<Long> ids, @Param("courseIds") Collection<Long> courseIds);

    /** shortcut: tối đa 200 đề mỗi khóa, phân trang khi vượt. Đề đã xuất bản của khóa; topicId null = không lọc; đề không gắn topic nào luôn khớp. */
    @Query(value = """
            select b.id from question_banks b
            where b.purpose = 'PRACTICE_SET' and b.status = 'PUBLISHED'
              and exists (select 1 from practice_set_courses pc where pc.bank_id = b.id and pc.course_id = :courseId)
              and (cast(:skill as varchar) is null or b.skill = cast(:skill as varchar))
              and (cast(:topicId as bigint) is null
                   or exists (select 1 from practice_set_topics pt where pt.bank_id = b.id and pt.topic_id = cast(:topicId as bigint))
                   or not exists (select 1 from practice_set_topics pt where pt.bank_id = b.id))
            order by b.id desc limit 200
            """, nativeQuery = true)
    List<Long> publishedOfCourse(@Param("courseId") long courseId, @Param("skill") String skill, @Param("topicId") Long topicId);

    /** [bankId, topicId, title] của các topic thuộc khóa này. */
    @Query(value = """
            select pt.bank_id, t.id, t.title from practice_set_topics pt
            join topics t on t.id = pt.topic_id join course_levels lv on lv.id = t.level_id
            where pt.bank_id in :ids and lv.course_id = :courseId order by pt.bank_id, t.id
            """, nativeQuery = true)
    List<Object[]> topicsOfCourse(@Param("ids") Collection<Long> ids, @Param("courseId") long courseId);

    /** [bankId, số lượt đã nộp, điểm cao nhất %]; lượt làm lại theo part (D-210) có đếm lượt nhưng không vào điểm cao nhất. */
    @Query(value = """
            select bank_id, count(*), max(case when max_score > 0 and not part_retry then score * 100.0 / max_score end)
            from student_exercise_attempts where user_id = :userId and bank_id in :ids and submitted_at is not null group by bank_id
            """, nativeQuery = true)
    List<Object[]> myStats(@Param("userId") long userId, @Param("ids") Collection<Long> ids);

    /** [bankId, id lượt đang mở mới nhất] */
    @Query(value = """
            select bank_id, max(id) from student_exercise_attempts
            where user_id = :userId and bank_id in :ids and submitted_at is null group by bank_id
            """, nativeQuery = true)
    List<Object[]> myOpen(@Param("userId") long userId, @Param("ids") Collection<Long> ids);
}
