package com.pps.smartenglish.catalog.repository;

import com.pps.smartenglish.catalog.domain.CourseCategory;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CourseCategoryRepository extends JpaRepository<CourseCategory, Long> {

    List<CourseCategory> findAllByOrderBySortOrderAscIdAsc();

    Optional<CourseCategory> findFirstByOrderBySortOrderAscIdAsc();

    @Query("select count(c) > 0 from CourseCategory c where lower(c.name) = lower(:name) and (:id is null or c.id <> :id)")
    boolean nameTaken(@Param("name") String name, @Param("id") Long id);

    /** Số khóa (mọi trạng thái) của từng danh mục: [categoryId, count]. */
    @Query("select c.categoryId, count(c) from Course c where c.categoryId is not null group by c.categoryId")
    List<Object[]> courseCounts();

    @Query("select count(c) from Course c where c.categoryId = :id")
    long countCourses(@Param("id") Long id);
}
