package com.pps.smartenglish.classroom.dto;

import com.pps.smartenglish.exercise.listening.ListeningDtos.RuleInput;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** FR-ASG-01..04. */
public final class AssignmentDtos {

    private AssignmentDtos() {}

    /**
     * Giao một bộ câu hỏi (bankId) hoặc một câu Viết/Nói chấm AI (questionId), đúng một trong hai (D-130).
     * studentIds trống hoặc vắng = cả lớp.
     * mode (D-155): PRACTICE|EXAM tùy chọn, chỉ khi giao cả bộ; vắng = theo chế độ của bộ.
     * forcedListening (FR-EX-10, D-136): ghi đè luật Nghe ép cho bài giao; chỉ với bộ ở chế độ LOCKED, trường vắng giữ luật của bộ.
     */
    public record CreateAssignment(
            Long bankId,
            Long questionId,
            @NotNull(message = "Hạn nộp là bắt buộc") Instant dueAt,
            @Size(max = 200, message = "Tối đa 200 học viên") List<Long> studentIds,
            @Valid RuleInput forcedListening,
            String mode) {}

    /** D-155: đổi chế độ bài giao; mode null = theo chế độ của bộ. */
    public record UpdateAssignment(String mode) {}

    /** mode: chế độ hiệu lực (bài giao, không thì bộ); null với bài giao câu Viết/Nói. questionId, questionType (WRITING, SPEAKING): bài giao câu Viết/Nói, null khi giao cả bộ. myStatus chỉ điền khi người xem là học viên. D-177: bài của bộ có Video, submitted chỉ đếm người đã xong (có lượt đạt), notPassed là số người đã nộp mà chưa đạt (nhân sự xem); myRetriesLeft là số lần làm lại còn lại của học viên khi myStatus là NOT_PASSED hoặc LATE_NOT_PASSED. */
    public record AssignmentView(Long id, Long classId, Long bankId, String bankTitle, Long questionId, String questionType, Instant dueAt,
                                 String status, boolean wholeClass, String myStatus,
                                 String mode, Integer recipients, Integer submitted, Integer notPassed, Integer myRetriesLeft) {}

    /** FR-ASG-01: nội dung đã xuất bản của khóa lớp mà giáo viên chọn để giao (cùng tập POST /assignments chấp nhận). kind = chế độ bộ PRACTICE|EXAM. */
    public record AssignableTree(Long courseId, List<AssignableTopic> topics) {}

    public record AssignableTopic(Long topicId, String title, int position, List<AssignableBank> banks, List<AssignableQuestion> aiQuestions) {}

    public record AssignableBank(Long bankId, String title, String kind, int questionCount, boolean forced) {}

    /** Luật Luyện ép của bộ để giáo viên dựng form ngưỡng khi giao bài; passPct null = part chưa có ngưỡng. Không có nội dung câu. */
    public record ForcedRuleView(String thresholdMode, int passPctTotal, List<ForcedPartView> parts, int playLimit, int hintEveryN,
                                 int wrongThreshold, int maxPlayLimit, int maxHintEveryN, int maxWrongThreshold, boolean hasAudio) {}

    public record ForcedPartView(Long groupId, String title, int questionCount, Integer passPct) {}

    /** type: WRITING | SPEAKING. */
    public record AssignableQuestion(Long questionId, String type, String title) {}

    /**
     * status: NOT_SUBMITTED, SUBMITTED, LATE (nộp sau hạn), OVERDUE (quá hạn chưa nộp), NOT_PASSED và LATE_NOT_PASSED (D-177: bộ có Video đã nộp, sau hạn thì LATE_NOT_PASSED, mà chưa có lượt đạt; tiến độ lấy lượt đạt, không có thì lượt mới nhất). finalScore = điểm giáo viên sửa mới nhất, không có thì điểm AI.
     * Bài giao Nghe ép (D-143): status, attemptId, submittedAt theo lượt nộp ĐẦU TIÊN (trễ hạn theo lượt đó), không có điểm (D-142); forced
     * có lượt mới nhất (số câu đúng, đạt chưa), số lần làm, đã có lượt nào đạt.
     * attemptId: id lượt làm bài; với bài giao câu Viết là id phiên viết, câu Nói là id lượt nói. Thang điểm bài Viết 100, bài Nói 9 band.
     */
    public record ProgressRow(Long userId, String displayName, String status, Long attemptId, Instant submittedAt, BigDecimal aiScore,
                              Integer maxScore, BigDecimal finalScore, String teacherComment,
                              com.pps.smartenglish.exercise.listening.ListeningDtos.ForcedProgress forced) {}

    public record GradeRequest(
            @DecimalMin(value = "0", message = "Điểm không âm")
            @Digits(integer = 6, fraction = 2, message = "Điểm tối đa 2 chữ số thập phân") BigDecimal score,
            @Size(max = 4000, message = "Nhận xét tối đa 4000 ký tự") String comment) {}

    public record GradeView(Long id, Long attemptId, BigDecimal score, String comment, Long gradedBy, Instant gradedAt) {}

    /** Kết quả của chính học viên cho một bài giao; điểm AI hiện ngay, điểm giáo viên sửa thay thế khi có (D-113). */
    public record MyResult(Long assignmentId, String status, Long attemptId, Instant submittedAt, BigDecimal aiScore, Integer maxScore,
                           BigDecimal finalScore, String teacherComment, Integer retriesLeft) {}

    /**
     * D-141: bài nộp câu Viết/Nói cho giáo viên. Đúng một trong hai: writing (phiên viết như học viên tự xem) hoặc speaking (lượt nói,
     * audioUrl ký ngắn hạn, kết quả gồm chép lời). audioDeleted: ghi âm đã xóa theo D-43, vẫn có chép lời và kết quả.
     */
    @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
    public record AiSubmissionDetail(Long assignmentId, Long userId, String questionType, Instant submittedAt,
                                     com.pps.smartenglish.ai.dto.WritingDtos.SessionView writing,
                                     com.pps.smartenglish.ai.speaking.SpeakingDtos.SubmissionView speaking, Boolean audioDeleted) {}
}
