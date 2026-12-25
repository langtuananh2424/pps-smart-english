package com.pps.smartenglish.placement;

import java.util.Map;

/** Body bắt đầu lượt có sẵn họ tên, số điện thoại hợp lệ. */
final class PlacementStartBody {

    private PlacementStartBody() {}

    static Map<String, Object> of(long testId) {
        return Map.of("testId", testId, "fullName", "Nguyễn Văn An", "phone", "0912345678");
    }
}
