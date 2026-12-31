package com.pps.smartenglish.lms.service;

import com.pps.smartenglish.catalog.api.FlashcardReader;
import com.pps.smartenglish.catalog.api.FlashcardReader.MediaUrls;
import com.pps.smartenglish.catalog.dto.VocabDtos.Kind;
import com.pps.smartenglish.catalog.dto.VocabDtos.Option;
import com.pps.smartenglish.catalog.dto.VocabDtos.Question;
import com.pps.smartenglish.catalog.dto.VocabDtos.Word;
import com.pps.smartenglish.lms.dto.VocabPracticeDtos.OptionView;
import com.pps.smartenglish.lms.dto.VocabPracticeDtos.QuestionView;
import com.pps.smartenglish.lms.dto.VocabPracticeDtos.ResultView;
import com.pps.smartenglish.lms.dto.VocabPracticeDtos.WordView;
import com.pps.smartenglish.lms.service.VocabSessionState.Answered;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;
import org.springframework.stereotype.Component;

/** Dựng dữ liệu trả học viên: ký link media một lượt, chỉ lộ đáp án của câu đã trả lời. */
@Component
class VocabPracticeViews {

    private final FlashcardReader flashcards;

    VocabPracticeViews(FlashcardReader flashcards) {
        this.flashcards = flashcards;
    }

    List<QuestionView> questions(List<Question> questions, Map<Integer, Answered> answers) {
        var audio = questions.stream().map(Question::audioAssetId).filter(Objects::nonNull).distinct().toList();
        var images = questions.stream().flatMap(q -> q.options() == null ? Stream.empty() : q.options().stream())
                .map(Option::imageAssetId).filter(Objects::nonNull).distinct().toList();
        var urls = flashcards.mediaUrls(audio, images);
        return questions.stream().map(q -> question(q, answers.get(q.id()), urls)).toList();
    }

    ResultView result(Question q, Answered a) {
        boolean all = a.correctCards().size() == q.words().size();
        return new ResultView(a.skipped() ? null : all, a.skipped(), a.answer(), q.key().option(), q.key().matches(), q.key().text(),
                words(q.words()));
    }

    static List<WordView> words(List<Word> words) {
        return words.stream().map(w -> new WordView(w.word(), w.meaning(), w.example())).toList();
    }

    private QuestionView question(Question q, Answered a, MediaUrls urls) {
        boolean gap = q.kind() == Kind.GAP;
        String text = q.key().text();
        return new QuestionView(q.id(), q.kind(), q.retryOf() != null, q.word(), q.meaning(), q.sentence(),
                gap ? text.substring(0, text.offsetByCodePoints(0, 1)) : null, gap ? text.length() : null,
                q.audioAssetId() == null ? null : urls.audio().get(q.audioAssetId()),
                options(q.items(), urls), options(q.options(), urls), a == null ? null : result(q, a));
    }

    private static List<OptionView> options(List<Option> options, MediaUrls urls) {
        return options == null ? null : options.stream()
                .map(o -> new OptionView(o.id(), o.text(), o.imageAssetId() == null ? null : urls.images().get(o.imageAssetId()))).toList();
    }
}
