package com.pps.smartenglish.catalog.steps;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LessonStepRepository extends JpaRepository<LessonStep, Long> {

    List<LessonStep> findByLessonIdOrderBySortOrder(Long lessonId);
}
