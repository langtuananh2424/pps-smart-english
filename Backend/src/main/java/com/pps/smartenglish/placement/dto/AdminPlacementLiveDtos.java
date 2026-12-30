package com.pps.smartenglish.placement.dto;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.placement.domain.CefrLevel;
import com.pps.smartenglish.exercise.dto.QuestionMediaDtos.QuestionMediaView;
import com.pps.smartenglish.placement.dto.PlacementDtos.GroupOut;
import com.pps.smartenglish.placement.dto.PlacementDtos.QuestionOut;
import com.pps.smartenglish.placement.dto.PlacementDtos.SkillResult;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/** Ca thi và màn chấm (đặc tả 17.5). */
public final class AdminPlacementLiveDtos {

    private AdminPlacementLiveDtos() {}

    /**
     * testId chỉ khi tạo. Vắng maxUses, expiresAt, skillOrder, skills: tạo thì lấy mặc định, sửa thì giữ. roomUrl vắng = giữ;
     * null hoặc rỗng = xóa.
     */
    public record SessionInput(@NotBlank(message = "{not_blank}") @Size(max = 200, message = "{text_max}") String name, Long testId,
                               JsonNode roomUrl, Integer maxUses, Instant expiresAt,
                               @Size(max = 5, message = "{items_max}") List<String> skillOrder, Integer listenLimit,
                               @Size(max = 5, message = "{items_max}") List<String> skills) {
        @Override
        public String toString() {
            return "SessionInput[testId=" + testId + "]"; // không để link phòng vào log
        }
    }

    /** Đổi link phòng của ca: phải gửi trường; null hoặc rỗng = xóa. */
    public record SessionRoom(@NotNull(message = "{required}") JsonNode roomUrl) {
        @Override
        public String toString() {
            return "SessionRoom[redacted]";
        }
    }

    /** skills null = đủ kỹ năng. url chứa mã link: chỉ có khi người xem có cms.manage, null với link tạo trước D-263. */
    public record SessionRow(Long id, String name, Long testId, String testTitle, String url, String roomUrl, int maxUses,
                             int usedCount, Instant expiresAt, Instant closedAt, List<String> skillOrder, int listenLimit,
                             Instant createdAt, List<String> skills) {
        @Override
        public String toString() {
            return "SessionRow[id=" + id + "]";
        }
    }

    public record SessionAttempt(Long id, String fullName, String phoneMasked, Instant startedAt, String status) {}

    public record Holder(Long id, String name) {}

    /** submittedAt: lúc nộp phần đó; null khi khách đang ở phần Nói (inRoom). */
    public record GradingRow(Long attemptId, String skill, String fullName, String phoneMasked, String testTitle, Long sessionId,
                             String sessionName, Instant submittedAt, Holder holder, boolean mine, BigDecimal band,
                             Instant gradedAt, boolean inRoom, String kind, Integer percent, CefrLevel level) {}

    public record GradingQuestion(Long id, Long groupId, String instruction, String prompt, String promptHtml, JsonNode payload, List<QuestionMediaView> media,
                                  String text, int wordCount) {}

    public record GradingWriting(List<GradingQuestion> questions, List<GroupOut> groups) {}

    public record GradingSpeaking(List<QuestionOut> questions, List<GroupOut> groups, Holder holder, boolean mine, boolean canGrade,
                                  boolean canRelease, BigDecimal band, String comment, Instant gradedAt, String roomUrl,
                                  boolean inRoom, Integer percent, CefrLevel level) {
        @Override
        public String toString() {
            return "GradingSpeaking[inRoom=" + inRoom + "]";
        }
    }

    /** Các trường ngoài speaking là của phần Viết; writing null khi chưa nộp Viết, speaking null khi chưa tới phần Nói. */
    public record GradingDetail(Long attemptId, String fullName, String phoneMasked, String testTitle, Long sessionId,
                                String sessionName, Instant submittedAt, Holder holder, boolean mine, BigDecimal band,
                                Instant gradedAt, String phone, Map<String, SkillResult> skills, GradingWriting writing, String comment,
                                boolean canGrade, boolean canRelease, GradingSpeaking speaking, String kind, Integer percent,
                                CefrLevel level) {
        @Override
        public String toString() {
            return "GradingDetail[attemptId=" + attemptId + "]";
        }
    }

    /** Đề IELTS cần band, đề CEFR cần percent; thang của đề tự kiểm (D-268). */
    public record GradeInput(BigDecimal band, BigDecimal percent, @Size(max = 5000, message = "{text_max}") String comment) {}
}
