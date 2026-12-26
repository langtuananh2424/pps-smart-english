package com.pps.smartenglish.ai.domain;

public enum AiJobKind {
    WRITING_GRADE,
    SCAFFOLD_FOLLOWUP,
    SCAFFOLD_DRAFT,
    REWRITE_GRADE,
    SPEAKING_GRADE,
    REFLEX_SET_GRADE,
    REFLEX_CLIP_WRITE_GRADE,
    REFLEX_CLIP_SPEAK_GRADE;

    /** Cần engine Nói, kể cả job chấm cả bộ đang chờ kết quả engine: engine ngừng thì nhóm này dồn lại. */
    public boolean needsSpeakingEngine() {
        return this == SPEAKING_GRADE || this == REFLEX_SET_GRADE || this == REFLEX_CLIP_SPEAK_GRADE;
    }
}
