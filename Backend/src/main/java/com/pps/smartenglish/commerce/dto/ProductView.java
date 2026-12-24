package com.pps.smartenglish.commerce.dto;

import com.pps.smartenglish.commerce.dto.OrderView.CourseRef;
import java.util.List;

/** included: khóa mở sẵn; choices: khóa học viên chọn tối đa choiceMax (FR-COM-08). */
public record ProductView(Long id, String type, String name, long priceVnd, Integer accessDays, Integer aiQuota,
                          List<Long> levelIds, List<CourseRef> included, List<CourseRef> choices, int choiceMax) {}
