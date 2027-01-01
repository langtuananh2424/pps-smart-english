package com.pps.smartenglish.catalog.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.pps.smartenglish.catalog.dto.VocabDtos.Answer;
import com.pps.smartenglish.catalog.dto.VocabDtos.Kind;
import java.util.List;
import java.util.Map;

/** FR-LMS-08: câu luyện trả ra ngoài, dùng chung cho học viên và xem trước ở CMS. Không có result thì không lộ đáp án hay mã thẻ. */
public final class VocabViewDtos {

    private VocabViewDtos() {}

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record OptionView(int id, String text, String imageUrl) {}

    /** firstLetter, length: gợi ý của Điền từ, để từ đồng nghĩa khác không bị hiểu là đáp án. result: có khi đã trả lời hoặc xem trước. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record QuestionView(int id, Kind kind, boolean retry, String word, String meaning, String sentence, String firstLetter,
                               Integer length, String audioUrl, List<OptionView> items, List<OptionView> options, ResultView result) {}

    public record WordView(String word, String meaning, String example) {}

    /** matches, option, text: đáp án đúng theo dạng câu. correct null khi bỏ qua. words cùng thứ tự với items của Nối cặp. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record ResultView(Boolean correct, boolean skipped, Answer answer, Integer option, Map<Integer, Integer> matches, String text,
                             List<WordView> words) {}

    /** Dữ liệu của bộ thẻ cho bài luyện. examples: ví dụ chứa đúng từ; badExampleCardIds: có ví dụ nhưng không dùng được cho Điền từ. */
    public record Readiness(boolean enough, int minCards, int images, int audios, int examples, List<Long> badExampleCardIds) {}
}
