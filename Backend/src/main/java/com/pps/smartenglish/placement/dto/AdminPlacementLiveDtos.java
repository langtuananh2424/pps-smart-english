package com.pps.smartenglish.placement.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.exercise.dto.QuestionMediaDtos.QuestionMediaView;
import com.pps.smartenglish.placement.dto.PlacementDtos.GroupOut;
import com.pps.smartenglish.placement.dto.PlacementDtos.QuestionOut;
import com.pps.smartenglish.placement.dto.PlacementDtos.SkillResult;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/** Link làm bài, ca thi, màn chấm (đặc tả 15.4). */
public final class AdminPlacementLiveDtos {

    private AdminPlacementLiveDtos() {}

    /** Trống: maxUses 1, hết hạn sau 30 ngày. */
    public record CreateLink(@NotNull(message = "{required}") Long testId, Integer maxUses, Instant expiresAt,
                             @Size(max = 500, message = "{text_max}") String note) {}

    /** url chứa mã link, chỉ trả một lần. */
    public record CreatedLink(Long id, String url) {
        @Override
        public String toString() {
            return "CreatedLink[id=" + id + "]";
        }
    }

    public record LinkRow(Long id, Long testId, String testTitle, int maxUses, int usedCount, Instant expiresAt, Instant revokedAt,
                          String note, Instant createdAt) {}

    public record LinkAttempt(Long id, String fullName, String phoneMasked, Instant startedAt, String status) {}

    /** capacity trống: tạo thì lấy mặc định cấu hình, sửa thì giữ nguyên. */
    /** roomUrl vắng = giữ nguyên; null hoặc rỗng = xóa. */
    public record SessionInput(@NotNull(message = "{required}") Instant startsAt,
                               @NotNull(message = "{required}") Instant entryUntil, Integer capacity, JsonNode roomUrl) {
        @Override
        public String toString() {
            return "SessionInput[startsAt=" + startsAt + "]"; // không để link phòng vào log
        }
    }

    /** Đổi link phòng của ca: phải gửi trường; null hoặc rỗng = xóa. */
    public record SessionRoom(@NotNull(message = "{required}") JsonNode roomUrl) {
        @Override
        public String toString() {
            return "SessionRoom[redacted]";
        }
    }

    /** Lời mời thi Nói; rỗng = không kèm link. */
    public record RoomInput(String roomUrl) {
        @Override
        public String toString() {
            return "RoomInput[redacted]";
        }
    }

    public record SessionRow(Long id, Instant startsAt, Instant entryUntil, int capacity, long booked, String status,
                             String roomUrl) {
        @Override
        public String toString() {
            return "SessionRow[id=" + id + "]";
        }
    }

    public record Holder(Long id, String name) {}

    public record GradingRow(Long attemptId, String skill, String fullName, String phoneMasked, String testTitle, Long sessionId,
                             Instant sessionStartsAt, Instant submittedAt, Holder holder, boolean mine, BigDecimal band,
                             Instant gradedAt, Instant requestedAt) {}

    public record GradingQuestion(Long id, Long groupId, String instruction, String prompt, String promptHtml, JsonNode payload, List<QuestionMediaView> media,
                                  String text, int wordCount) {}

    public record GradingWriting(List<GradingQuestion> questions, List<GroupOut> groups) {}

    /** available: đang ở hàng chờ Nói (mời, chấm được) hoặc đã có band. requestedAt chỉ có khi đang chờ duyệt. */
    public record GradingSpeaking(List<QuestionOut> questions, List<GroupOut> groups, Holder holder, boolean mine, boolean canGrade,
                                  boolean canRelease, BigDecimal band, String comment, Instant gradedAt, Instant invitedAt,
                                  String roomUrl, Long sessionId, String sessionRoomUrl, Instant absentAt, boolean retake, boolean available,
                                  Instant requestedAt) {
        @Override
        public String toString() {
            return "GradingSpeaking[retake=" + retake + "]";
        }
    }

    public record GradingDetail(Long attemptId, String fullName, String phoneMasked, String testTitle, Long sessionId,
                                Instant sessionStartsAt, Instant submittedAt, Holder holder, boolean mine, BigDecimal band,
                                Instant gradedAt, String phone, Map<String, SkillResult> skills, GradingWriting writing, String comment,
                                boolean canGrade, boolean canRelease,
                                @JsonInclude(JsonInclude.Include.NON_NULL) GradingSpeaking speaking) {
        @Override
        public String toString() {
            return "GradingDetail[attemptId=" + attemptId + "]";
        }
    }

    public record GradeInput(@NotNull(message = "{required}") BigDecimal band, @Size(max = 5000, message = "{text_max}") String comment) {}
}
