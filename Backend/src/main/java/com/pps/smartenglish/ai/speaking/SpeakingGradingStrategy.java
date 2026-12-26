package com.pps.smartenglish.ai.speaking;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.ai.provider.AiCallException;
import com.pps.smartenglish.ai.provider.AiUsage;
import com.pps.smartenglish.ai.speaking.EngineModels.Transcript;
import com.pps.smartenglish.ai.speaking.SpeakingScorer.Pronunciation;

/** Cách chấm một bản ghi đã đủ rõ, chọn theo loại câu (D-177): Nói thường chấm band IELTS, Video phản xạ chấm GV, DM, P theo %. */
interface SpeakingGradingStrategy {

    record Ctx(JsonNode in, Transcript transcript, Pronunciation pron, double durationSec) {}

    record Graded(SpeakingResult result, AiUsage usage) {}

    boolean supports(JsonNode input);

    /** false: chấm chỉ bằng engine, mạch của model mở cũng không phải chờ. */
    default boolean usesModel() {
        return true;
    }

    Graded grade(Ctx c) throws AiCallException;
}
