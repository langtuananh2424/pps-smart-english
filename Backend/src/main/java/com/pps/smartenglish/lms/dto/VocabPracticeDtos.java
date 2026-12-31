package com.pps.smartenglish.lms.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.pps.smartenglish.catalog.dto.VocabDtos.Answer;
import com.pps.smartenglish.catalog.dto.VocabDtos.Kind;
import java.util.List;
import java.util.Map;

/** FR-LMS-08: dữ liệu trả học viên. Câu chưa trả lời không kèm đáp án hay mã thẻ. */
public final class VocabPracticeDtos {

    private VocabPracticeDtos() {}

    /** skipped: audio hoặc ảnh không tải được; câu bỏ qua không tính vào kết quả. */
    public record AnswerRequest(Integer questionId, Answer answer, Boolean skipped) {}

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record OptionView(int id, String text, String imageUrl) {}

    /** firstLetter, length: gợi ý của Điền từ, để từ đồng nghĩa khác không bị hiểu là đáp án. result: có khi đã trả lời. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record QuestionView(int id, Kind kind, boolean retry, String word, String meaning, String sentence, String firstLetter,
                               Integer length, String audioUrl, List<OptionView> items, List<OptionView> options, ResultView result) {}

    public record WordView(String word, String meaning, String example) {}

    /** matches, option, text: đáp án đúng theo dạng câu. correct null khi bỏ qua. words cùng thứ tự với items của Nối cặp. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record ResultView(Boolean correct, boolean skipped, Answer answer, Integer option, Map<Integer, Integer> matches, String text,
                             List<WordView> words) {}

    /** first: lần đầu xong bộ này nên có XP (GET /api/me/xp/flashcard-sets/{setId}). */
    public record Summary(int correctWords, int totalWords, List<WordView> wrongWords, boolean first) {}

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record SessionView(long id, long setId, long courseId, String title, List<QuestionView> questions, Summary summary) {}

    /** retries: câu hỏi lại vừa thêm vào cuối phiên. summary: có khi phiên đã xong. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record AnswerResponse(ResultView result, List<QuestionView> retries, Summary summary) {}
}
