package com.pps.smartenglish.ai.provider;

import java.time.Duration;
import java.util.Optional;

/** Cổng gọi LLM chấm bài; thay nhà cung cấp chỉ cần thêm một bean triển khai interface này. */
public interface AiGradingProvider {

    /** Chỉ đọc: có giá trị khi đang ngắt mạch, để khỏi làm việc tốn kém trước một lời gọi chắc chắn bị hoãn. */
    default Optional<Duration> unavailableFor() {
        return Optional.empty();
    }

    /**
     * Gọi một lần, không tự thử lại (worker lo việc thử lại có giãn cách).
     * Lỗi luôn là {@link AiCallException} đã phân loại tạm thời hoặc vĩnh viễn.
     */
    <T> AiResult<T> complete(AiCall<T> call) throws AiCallException;
}
