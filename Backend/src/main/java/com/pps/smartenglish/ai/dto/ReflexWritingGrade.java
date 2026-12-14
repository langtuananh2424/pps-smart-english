package com.pps.smartenglish.ai.dto;

import java.util.List;

/** Output của reflex-writing-gv.md (D-177): bước Viết của VIDEO_SHORT chỉ chấm GV; correctedAnswer và practiceTip chỉ có khi được yêu cầu. */
public record ReflexWritingGrade(ReflexCriterion gv, List<String> gates, int redGrammarErrors, String feedback,
                                 String correctedAnswer, String practiceTip) {}
