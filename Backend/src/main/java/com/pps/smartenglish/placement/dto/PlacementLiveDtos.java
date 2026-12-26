package com.pps.smartenglish.placement.dto;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.placement.dto.PlacementDtos.GroupOut;
import com.pps.smartenglish.placement.dto.PlacementDtos.QuestionOut;
import com.pps.smartenglish.placement.service.PlacementStage;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;

/** DTO của lượt làm qua ca thi (D-263). Record mang mã, token, link phòng hay số điện thoại che toString để không vào log. */
public final class PlacementLiveDtos {

    private PlacementLiveDtos() {}

    public record ResolveRequest(@Size(max = 200, message = "{text_max}") String token) {
        @Override
        public String toString() {
            return "ResolveRequest[redacted]";
        }
    }

    /** timeLimitSec null = phần Nói. */
    public record StepPreview(String skill, long questionCount, Integer timeLimitSec) {}

    public record LinkTest(Long testId, String title, String kind, String sessionName, List<StepPreview> steps) {}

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

    /** roomUrl null = ca không có link phòng. */
    public record SpeakingState(String roomUrl) {
        @Override
        public String toString() {
            return "SpeakingState[redacted]";
        }
    }

    public record SpeakingPaper(List<QuestionOut> questions, List<GroupOut> groups) {}

    /** status: DONE, CURRENT, TODO. */
    public record StepView(String skill, String status, Integer timeLimitSec) {}

    /** remainingSec chỉ có khi stage RUNNING; speaking chỉ có khi phần Nói tới lượt hoặc đã xong mà chưa có band; listenLimit null = nghe tự do. */
    public record Live(PlacementStage stage, String code, List<StepView> steps, Long remainingSec, boolean canDefer,
                       SpeakingState speaking, Instant serverNow, int refreshSec, Integer listenLimit) {
        @Override
        public String toString() {
            return "Live[stage=" + stage + "]";
        }
    }

    public record MyLive(Long attemptId) {}

    /** Một câu trả lời của phần có đồng hồ: phần tự chấm dùng answer, phần Viết dùng text. */
    public record StepAnswer(@NotNull(message = "{required}") Long questionId, JsonNode answer, Long timeSpentMs,
                             @Size(max = 20000, message = "{text_max}") String text) {}

    public record StepAnswers(@NotNull(message = "{required}") @Size(max = 500, message = "{question_answers_max}")
            List<@Valid @NotNull(message = "{required}") StepAnswer> answers) {}

    /** Bài Viết đã lưu. */
    public record WritingAnswer(Long questionId, String text) {}

    /** draft: mảng câu trả lời đã lưu, cùng dạng với body gửi lên. listenLimit chỉ có ở phần Nghe có đặt số lần nghe. */
    public record StepStarted(String skill, Instant deadlineAt, long remainingSec, int timeLimitSec, List<QuestionOut> questions,
                              List<GroupOut> groups, JsonNode draft, Integer listenLimit) {}

    /** limit 0 = không giới hạn (remaining null). used: số lần đã bắt đầu; 0 thì web tự phát. active: có lần nghe đang dở, phát tiếp từ positionMs. */
    public record ListenState(int limit, Integer remaining, int used, long positionMs, boolean active) {}

    public record ListenGrant(String url, int limit, Integer remaining, long positionMs) {
        @Override
        public String toString() {
            return "ListenGrant[redacted]"; // link ký
        }
    }

    public record ListenProgress(@PositiveOrZero(message = "{not_negative}") long positionMs, boolean ended) {}
}
