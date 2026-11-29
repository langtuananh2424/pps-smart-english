package com.pps.smartenglish.ai.dto;

import java.util.List;

/** Một tiêu chí do model chấm theo rubric v3: đúng 5 checkpoint (0, 0.5 hoặc 1) và trần % do cổng chặn (100 nếu không có). Phần trăm do code tính. */
public record ReflexCriterion(List<Double> checkpoints, int capPercent) {}
