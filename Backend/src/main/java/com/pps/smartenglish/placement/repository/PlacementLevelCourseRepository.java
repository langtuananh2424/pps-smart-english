package com.pps.smartenglish.placement.repository;

import com.pps.smartenglish.placement.domain.CefrLevel;
import com.pps.smartenglish.placement.domain.PlacementLevelCourse;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PlacementLevelCourseRepository extends JpaRepository<PlacementLevelCourse, CefrLevel> {}
