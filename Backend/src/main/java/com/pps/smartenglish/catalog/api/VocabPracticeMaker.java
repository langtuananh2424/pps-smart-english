package com.pps.smartenglish.catalog.api;

import com.pps.smartenglish.catalog.dto.FlashcardDtos.Card;
import com.pps.smartenglish.catalog.dto.VocabDtos.Answer;
import com.pps.smartenglish.catalog.dto.VocabDtos.CardStat;
import com.pps.smartenglish.catalog.dto.VocabDtos.Question;
import com.pps.smartenglish.catalog.dto.VocabViewDtos.Readiness;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.random.RandomGenerator;

/** FR-LMS-08: sinh và chấm câu luyện từ thẻ. Không đọc ghi CSDL: phiên của học viên (lms) và xem trước (CMS) dùng chung. */
public interface VocabPracticeMaker {

    /** Đủ số thẻ khác nghĩa để luyện. */
    boolean enough(List<Card> cards);

    /** Dữ liệu bộ thẻ có gì, thiếu gì (màn soạn). */
    Readiness readiness(List<Card> cards);

    /** Phiên mẫu cho người soạn: coi như từ đã luyện nhiều ít khác nhau để thấy đủ các dạng. */
    List<Question> sample(List<Card> cards, List<Card> pool, RandomGenerator random);

    /** pool: thẻ của các bộ khác cùng Topic, chỉ dùng làm đáp án nhiễu. remembered: thẻ đã bấm "Nhớ rồi". */
    List<Question> plan(List<Card> cards, List<Card> pool, Map<Long, CardStat> stats, Set<Long> remembered, RandomGenerator random);

    /** Mã các thẻ trả lời đúng. 400 nếu câu trả lời sai định dạng. */
    Set<Long> grade(Question question, Answer answer);

    /** Câu hỏi lại cho một từ sai; rỗng nếu từ không thuộc câu. */
    Optional<Question> retry(Question question, long cardId, RandomGenerator random);
}
