package com.pps.smartenglish.placement.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.placement.domain.PlacementAttempt;
import com.pps.smartenglish.placement.domain.PlacementStep;
import com.pps.smartenglish.placement.dto.PlacementLiveDtos.StepAnswer;
import java.time.Instant;
import java.util.List;

/** Cách xử lý một phần có đồng hồ theo kỹ năng: tự chấm hoặc Viết. Phần Nói không có bài nộp. */
interface PlacementTimedPart {

    boolean handles(String skill);

    /** Kiểm bài gửi lên, trả JSON để lưu nháp hoặc nộp. */
    JsonNode check(PlacementAttempt a, PlacementStep step, List<StepAnswer> answers);

    /** Chốt phần bằng bài đã kiểm; given null = nộp theo nháp. */
    void finish(PlacementAttempt a, PlacementStep step, JsonNode given, Instant now);
}
