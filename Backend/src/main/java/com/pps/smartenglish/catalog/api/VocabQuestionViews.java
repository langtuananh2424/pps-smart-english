package com.pps.smartenglish.catalog.api;

import com.pps.smartenglish.catalog.dto.VocabDtos.Outcome;
import com.pps.smartenglish.catalog.dto.VocabDtos.Question;
import com.pps.smartenglish.catalog.dto.VocabDtos.Word;
import com.pps.smartenglish.catalog.dto.VocabViewDtos.QuestionView;
import com.pps.smartenglish.catalog.dto.VocabViewDtos.ResultView;
import com.pps.smartenglish.catalog.dto.VocabViewDtos.WordView;
import java.util.List;
import java.util.Map;

/** Dựng câu luyện trả ra ngoài: ký link media một lượt, chỉ lộ đáp án của câu có trong outcomes. */
public interface VocabQuestionViews {

    List<QuestionView> questions(List<Question> questions, Map<Integer, Outcome> outcomes);

    ResultView result(Question question, Outcome outcome);

    List<WordView> words(List<Word> words);
}
