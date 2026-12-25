package com.pps.smartenglish.placement.dto;

import com.pps.smartenglish.placement.domain.CefrLevel;
import com.pps.smartenglish.placement.dto.PlacementDtos.SkillResult;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;

/** Kết quả đầu vào cho nhân sự (FR-ADM-06). Không có token hay câu trả lời. */
public final class AdminPlacementDtos {

    private AdminPlacementDtos() {}

    public record ResultRow(Long id, String fullName, String phoneMasked, Long testId, String testTitle, String kind, boolean guest,
                            String status, Instant startedAt, Instant submittedAt, BigDecimal overallBand, CefrLevel overallLevel) {}

    public record ResultDetail(Long id, String fullName, String phone, String phoneMasked, Long testId, String testTitle, String kind,
                               boolean guest, String status, Instant startedAt, Instant submittedAt, BigDecimal overallBand,
                               CefrLevel overallLevel, Map<String, SkillResult> skills) {
        @Override
        public String toString() {
            return "ResultDetail[id=" + id + "]"; // không để số điện thoại vào log
        }
    }

    public record TestOption(Long id, String title) {}
}
