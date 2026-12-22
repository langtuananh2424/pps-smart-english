package com.pps.smartenglish.exercise.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.pps.smartenglish.exercise.domain.QuestionType;
import org.junit.jupiter.api.Test;

/** Tester D-240: câu Đọc to từ tự chấm (không qua Cam) nên vào Luyện thêm nhóm AUTO, không vào Viết/Nói; chỉ ở bộ luyện tập nên không chấm lại. */
class ExtraKindPronounceWordTest {

    @Test
    void readAloudWordIsAnAutoExtraPracticeType() {
        assertEquals(ExtraKind.AUTO, ExtraKind.of(QuestionType.PRONOUNCE_WORD));
        assertTrue(ExtraKind.usable(QuestionType.PRONOUNCE_WORD, null));
        assertTrue(ExtraKind.AUTO.types().contains("PRONOUNCE_WORD"));
        assertFalse(ExtraKind.SPEAKING.types().contains("PRONOUNCE_WORD"), "không trừ lượt Cam như câu Nói");
        assertTrue(ExtraKind.allTypes().contains("PRONOUNCE_WORD"));
    }

    @Test
    void readAloudWordIsPracticeOnlyAndNotRegradable() {
        assertTrue(QuestionType.PRONOUNCE_WORD.practiceOnly());
        assertFalse(QuestionType.PRONOUNCE_WORD.regradable());
        assertFalse(QuestionType.PRONOUNCE_WORD.isSpeakingLike(), "không đi luồng phiên Nói gắn lượt");
        assertFalse(ResultAssembler.AI_SESSION_TYPES.contains(QuestionType.PRONOUNCE_WORD));
        for (QuestionType t : QuestionType.values()) {
            // Clip phản xạ (D-247) cũng chỉ dùng ngoài chế độ thi và đề đầu vào
            if (t != QuestionType.PRONOUNCE_WORD && t != QuestionType.REFLEX_CLIP) {
                assertFalse(t.practiceOnly(), t + " không bị giới hạn bộ luyện tập");
            }
        }
    }
}
