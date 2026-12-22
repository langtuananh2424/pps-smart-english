package com.pps.smartenglish.ai.domain;

/** Tác vụ tính lượt; trọng số lưu ở bảng ai_task_weights (D-32). REFLEX_CLIP_*: một vòng viết và cả clip ở bước nói (D-247). */
public enum AiTask { REWRITE_SET, WRITING_TASK1, WRITING_TASK2, SPEAKING_PART, REFLEX_SET, REFLEX_CLIP_WRITE, REFLEX_CLIP_SPEAK }
