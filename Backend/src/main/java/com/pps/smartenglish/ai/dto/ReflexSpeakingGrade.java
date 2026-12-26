package com.pps.smartenglish.ai.dto;

import java.util.List;

/** Output của reflex-speaking-rubric.md (D-177): GV và DM; P do engine đo. Cổng C3, C4 và điểm tổng do code tính. */
public record ReflexSpeakingGrade(ReflexCriterion gv, ReflexCriterion dm, List<String> gates, int redGrammarErrors, String feedback) {}
