package com.pps.smartenglish.placement.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.pps.smartenglish.placement.dto.PlacementDtos.GroupOut;
import com.pps.smartenglish.placement.dto.PlacementDtos.QuestionOut;
import com.pps.smartenglish.placement.service.PlacementStage;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/** DTO của lượt làm bằng link (đợt 2, D-262). Record mang mã, token hay số điện thoại che toString để không vào log. */
public final class PlacementLiveDtos {

    private PlacementLiveDtos() {}

    public record ResolveRequest(@Size(max = 200, message = "{text_max}") String token) {
        @Override
        public String toString() {
            return "ResolveRequest[redacted]";
        }
    }

    /** writingTimeLimitSec null = đề không có phần Viết. */
    public record LinkTest(Long testId, String title, String kind, long questionCount, int timeLimitSec,
                           Map<String, Long> questionsBySkill, Integer writingTimeLimitSec) {}

    public record ResumeRequest(@Size(max = 30, message = "{text_max}") String phone,
                                @Size(max = 30, message = "{text_max}") String code) {
        @Override
        public String toString() {
            return "ResumeRequest[redacted]";
        }
    }

    public record Resumed(Long attemptId, String guestToken) {
        @Override
        public String toString() {
            return "Resumed[attemptId=" + attemptId + "]";
        }
    }

    public record SessionRef(Long id, Instant startsAt, Instant entryUntil) {}

    public record SessionOption(Long id, Instant startsAt, Instant entryUntil, long seatsLeft) {}

    public record ChooseSession(@NotNull(message = "{required}") Long sessionId) {}

    public record SpeakingState(boolean invited, boolean requested, String roomUrl) {
        @Override
        public String toString() {
            return "SpeakingState[invited=" + invited + "]";
        }
    }

    public record SpeakingPaper(List<QuestionOut> questions, List<GroupOut> groups) {}

    /** speaking vắng khi lượt không có Nói hoặc chưa nộp Viết. */
    public record Live(PlacementStage stage, String code, SessionRef session, String sessionIssue, Long writingRemainingSec,
                       Integer writingTimeLimitSec, Instant serverNow, int refreshSec,
                       @JsonInclude(JsonInclude.Include.NON_NULL) SpeakingState speaking, boolean retake) {
        @Override
        public String toString() {
            return "Live[stage=" + stage + "]";
        }
    }

    public record MyLive(Long attemptId) {}

    public record WritingAnswer(@NotNull(message = "{required}") Long questionId,
                                @NotNull(message = "{required}") @Size(max = 20000, message = "{text_max}") String text) {}

    public record WritingAnswers(@NotNull(message = "{required}") @Size(max = 50, message = "{items_max}")
            List<@Valid @NotNull(message = "{required}") WritingAnswer> answers) {}

    public record WritingStarted(Instant deadlineAt, long remainingSec, int timeLimitSec, List<QuestionOut> questions,
                                 List<GroupOut> groups, List<WritingAnswer> draft) {}
}
