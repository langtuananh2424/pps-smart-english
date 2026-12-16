package com.pps.smartenglish.exercise.repository;

import com.pps.smartenglish.exercise.domain.QuestionBank;
import java.util.List;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** FR-ADM-02: tìm bộ trên toàn CMS. Mượn QuestionBank làm kiểu gốc (như PracticeSetRepository). */
public interface BankSearchRepository extends Repository<QuestionBank, Long> {

    /**
     * Cùng tập bộ với danh sách theo topic (bộ có topic, thuộc khóa); đề luyện tập/đề đầu vào không có topic nên không vào đây.
     * Cột: id, title, mode, purpose, is_trial, status, số câu còn hiệu lực, course id/title, topic id/title, updated_at.
     * q là mẫu LIKE đã chuẩn hóa chữ thường, thoát bằng '!'; tham số null = không lọc. Mới nhất trước, con trỏ theo id.
     */
    @Query(value = """
            select b.id, b.title, b.mode, b.purpose, b.is_trial, b.status,
                   (select count(*) from questions q where q.bank_id = b.id and q.archived_at is null),
                   c.id, c.title, t.id, t.title, b.updated_at
            from question_banks b
            join topics t on t.id = b.topic_id
            join course_levels lv on lv.id = t.level_id
            join courses c on c.id = lv.course_id
            where (cast(:q as varchar) is null or lower(b.title) like cast(:q as varchar) escape '!')
              and (cast(:courseId as bigint) is null or c.id = cast(:courseId as bigint))
              and (cast(:topicId as bigint) is null or t.id = cast(:topicId as bigint))
              and (cast(:status as varchar) is null or b.status = cast(:status as varchar))
              and b.id < :before
            order by b.id desc limit :size
            """, nativeQuery = true)
    List<Object[]> search(@Param("q") String q, @Param("courseId") Long courseId, @Param("topicId") Long topicId,
                          @Param("status") String status, @Param("before") long before, @Param("size") int size);

    /** Số bộ theo topic (cùng phạm vi với search: bộ có topic, thuộc khóa). Cột: course id, topic id, tổng, số bộ nháp. */
    @Query(value = """
            select c.id, t.id, count(*), count(*) filter (where b.status = 'DRAFT')
            from question_banks b
            join topics t on t.id = b.topic_id
            join course_levels lv on lv.id = t.level_id
            join courses c on c.id = lv.course_id
            group by c.id, t.id
            """, nativeQuery = true)
    List<Object[]> countByTopic();
}
