package com.pps.smartenglish.lms.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.pps.smartenglish.catalog.dto.VocabDtos.Answer;
import com.pps.smartenglish.catalog.dto.VocabViewDtos.QuestionView;
import com.pps.smartenglish.catalog.dto.VocabViewDtos.ResultView;
import com.pps.smartenglish.catalog.dto.VocabViewDtos.WordView;
import java.util.List;

/** FR-LMS-08: dữ liệu trả học viên. Câu chưa trả lời không kèm đáp án hay mã thẻ. */
public final class VocabPracticeDtos {

    private VocabPracticeDtos() {}

    /** skipped: audio hoặc ảnh không tải được; câu bỏ qua không tính vào kết quả. */
    public record AnswerRequest(Integer questionId, Answer answer, Boolean skipped) {}

    /** first: lần đầu xong bộ này nên có XP (GET /api/me/xp/flashcard-sets/{setId}). */
    public record Summary(int correctWords, int totalWords, List<WordView> wrongWords, boolean first) {}

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record SessionView(long id, long setId, long courseId, String title, List<QuestionView> questions, Summary summary) {}

    /** retries: câu hỏi lại vừa thêm vào cuối phiên. summary: có khi phiên đã xong. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record AnswerResponse(ResultView result, List<QuestionView> retries, Summary summary) {}
}
