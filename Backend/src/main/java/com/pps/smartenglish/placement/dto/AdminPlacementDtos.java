package com.pps.smartenglish.placement.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.pps.smartenglish.placement.domain.CefrLevel;
import com.pps.smartenglish.placement.dto.PlacementDtos.ManualSkill;
import com.pps.smartenglish.placement.dto.PlacementDtos.SkillResult;
import com.pps.smartenglish.placement.dto.PlacementLiveDtos.StepView;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/** Kết quả đầu vào cho nhân sự (FR-ADM-06). Không có token hay câu trả lời. */
public final class AdminPlacementDtos {

    private AdminPlacementDtos() {}

    /** Ca thi mà lượt đến từ đó; không mang mã hay hash. */
    public record SessionRef(Long id, String name) {}

    public record SessionOption(Long id, String name, String testTitle) {}

    /** status: IN_PROGRESS, GRADING, DONE (đặc tả 17.5). */
    public record ResultRow(Long id, String fullName, String phoneMasked, Long testId, String testTitle, String kind, boolean guest,
                            String status, Instant startedAt, Instant submittedAt, BigDecimal overallBand, CefrLevel overallLevel,
                            SessionRef session) {}

    /** examCode chỉ có khi người xem có student.support; steps chỉ có ở lượt theo từng phần đang làm. */
    public record ResultDetail(Long id, String fullName, String phone, String phoneMasked, Long testId, String testTitle, String kind,
                               boolean guest, String status, Instant startedAt, Instant submittedAt, BigDecimal overallBand,
                               CefrLevel overallLevel, Map<String, SkillResult> skills, SessionRef session, boolean partial,
                               Map<String, ManualSkill> manualSkills, List<String> pendingSkills,
                               @JsonInclude(JsonInclude.Include.NON_NULL) String examCode,
                               @JsonInclude(JsonInclude.Include.NON_NULL) List<StepView> steps) {
        @Override
        public String toString() {
            return "ResultDetail[id=" + id + "]"; // không để số điện thoại, mã vào log
        }
    }

    public record TestOption(Long id, String title) {}
}
