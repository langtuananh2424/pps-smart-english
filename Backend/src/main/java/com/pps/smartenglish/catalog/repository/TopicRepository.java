package com.pps.smartenglish.catalog.repository;

import com.pps.smartenglish.catalog.domain.Topic;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TopicRepository extends JpaRepository<Topic, Long> {

    List<Topic> findByLevelIdInOrderBySortOrderAscIdAsc(Collection<Long> levelIds);

    /** Đường đọc của học viên: chỉ topic đã PUBLISHED. */
    List<Topic> findByLevelIdInAndStatusOrderBySortOrderAscIdAsc(Collection<Long> levelIds, String status);

    /** Topic học thử của khóa (D-57: tối đa một). */
    /** Topic dùng bộ câu hỏi này làm kiểm tra chương (D-118). */
    Optional<Topic> findByChapterTestBankId(Long bankId);

    /** Topic đã xuất bản có kiểm tra chương của một khóa, theo thứ tự học. */
    @Query("""
            select t from Topic t, CourseLevel lv
            where t.levelId = lv.id and lv.courseId = :courseId and lv.status = 'PUBLISHED' and t.status = 'PUBLISHED'
              and t.chapterTestBankId is not null order by lv.sortOrder, lv.id, t.sortOrder, t.id
            """)
    List<Topic> findPublishedWithChapterTest(@Param("courseId") Long courseId);

    @Query("select t from Topic t, CourseLevel lv where t.levelId = lv.id and lv.courseId = :courseId and t.freeTrial = true")
    List<Topic> findFreeTrialByCourse(@Param("courseId") Long courseId);

    /**
     * FR-LMS-06: khóa dòng topic rồi đọc layout_version thẳng từ DB (không qua entity trong persistence context),
     * để hai lần lưu bố cục cùng lúc chạy tuần tự. Rỗng nếu không có topic.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t.layoutVersion from Topic t where t.id = :id")
    Optional<Integer> lockLayoutVersion(@Param("id") Long id);

    boolean existsByLevelId(Long levelId);
}
