package com.pps.smartenglish.catalog.vocab;

import com.pps.smartenglish.catalog.api.FlashcardReader;
import com.pps.smartenglish.catalog.api.FlashcardReader.MediaUrls;
import com.pps.smartenglish.catalog.api.VocabQuestionViews;
import com.pps.smartenglish.catalog.dto.VocabDtos.Kind;
import com.pps.smartenglish.catalog.dto.VocabDtos.Option;
import com.pps.smartenglish.catalog.dto.VocabDtos.Outcome;
import com.pps.smartenglish.catalog.dto.VocabDtos.Question;
import com.pps.smartenglish.catalog.dto.VocabDtos.Word;
import com.pps.smartenglish.catalog.dto.VocabViewDtos.OptionView;
import com.pps.smartenglish.catalog.dto.VocabViewDtos.QuestionView;
import com.pps.smartenglish.catalog.dto.VocabViewDtos.ResultView;
import com.pps.smartenglish.catalog.dto.VocabViewDtos.WordView;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;
import org.springframework.stereotype.Component;

@Component
class SignedQuestionViews implements VocabQuestionViews {

    private final FlashcardReader flashcards;

    SignedQuestionViews(FlashcardReader flashcards) {
        this.flashcards = flashcards;
    }

    @Override
    public List<QuestionView> questions(List<Question> questions, Map<Integer, Outcome> outcomes) {
        var audio = questions.stream().map(Question::audioAssetId).filter(Objects::nonNull).distinct().toList();
        var images = questions.stream().flatMap(q -> q.options() == null ? Stream.empty() : q.options().stream())
                .map(Option::imageAssetId).filter(Objects::nonNull).distinct().toList();
        var urls = flashcards.mediaUrls(audio, images);
        return questions.stream().map(q -> question(q, outcomes.get(q.id()), urls)).toList();
    }

    @Override
    public ResultView result(Question q, Outcome o) {
        boolean all = o.correctCards().size() == q.words().size();
        return new ResultView(o.skipped() ? null : all, o.skipped(), o.answer(), q.key().option(), q.key().matches(), q.key().text(),
                words(q.words()));
    }

    @Override
    public List<WordView> words(List<Word> words) {
        return words.stream().map(w -> new WordView(w.word(), w.meaning(), w.example())).toList();
    }

    private QuestionView question(Question q, Outcome o, MediaUrls urls) {
        boolean gap = q.kind() == Kind.GAP;
        String text = q.key().text();
        return new QuestionView(q.id(), q.kind(), q.retryOf() != null, q.word(), q.meaning(), q.sentence(),
                gap ? text.substring(0, text.offsetByCodePoints(0, 1)) : null, gap ? text.length() : null,
                q.audioAssetId() == null ? null : urls.audio().get(q.audioAssetId()),
                options(q.items(), urls), options(q.options(), urls), o == null ? null : result(q, o));
    }

    private static List<OptionView> options(List<Option> options, MediaUrls urls) {
        return options == null ? null : options.stream()
                .map(o -> new OptionView(o.id(), o.text(), o.imageAssetId() == null ? null : urls.images().get(o.imageAssetId()))).toList();
    }
}
