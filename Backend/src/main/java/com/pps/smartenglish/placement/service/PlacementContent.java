package com.pps.smartenglish.placement.service;

import com.pps.smartenglish.exercise.content.RichText;
import com.pps.smartenglish.exercise.domain.Question;
import com.pps.smartenglish.exercise.domain.QuestionChoice;
import com.pps.smartenglish.exercise.dto.BankResponse.QuestionView;
import com.pps.smartenglish.exercise.service.BankService;
import com.pps.smartenglish.exercise.service.QuestionMediaService;
import com.pps.smartenglish.exercise.service.QuestionSet;
import com.pps.smartenglish.placement.dto.PlacementDtos.QuestionOut;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.springframework.stereotype.Component;

/** Dựng câu hỏi trả cho người làm bài: không kèm đáp án. */
@Component
class PlacementContent {

    private final QuestionMediaService media;
    private final RichText rich;

    PlacementContent(QuestionMediaService media, RichText rich) {
        this.media = media;
        this.rich = rich;
    }

    List<QuestionOut> questions(QuestionSet set, Duration linkTtl, long attemptId) {
        List<Question> qs = set.questions();
        // D-134/D-135: HTML và ảnh của đề, nạp theo lô (một lần cho cả đề) như BankService.get
        var html = rich.render(Stream.concat(qs.stream().map(Question::getPromptHtml),
                qs.stream().flatMap(q -> set.choices().getOrDefault(q.getId(), List.of()).stream()).map(QuestionChoice::getContentHtml))
                .toList(), linkTtl);
        var mediaByQuestion = media.forQuestions(qs.stream().map(Question::getId).toList(), linkTtl);
        List<QuestionView> views = BankService.questionViews(set, Map.of(), mediaByQuestion, html, attemptId);
        return IntStream.range(0, qs.size()).mapToObj(i -> {
            var v = views.get(i);
            return new QuestionOut(v.id(), qs.get(i).getSkill(), v.type(), v.instruction(), v.prompt(), v.promptHtml(), v.payload(),
                    v.choices(), v.media(), v.variant(), v.groupId());
        }).toList();
    }
}
