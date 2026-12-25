package com.pps.smartenglish.catalog.steps;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.List;

public record StepContent(
        @Size(max = 160) String title,
        @Size(max = 32) List<@NotNull @Valid Line> lines,
        @Size(max = 200) List<@NotNull @Valid Option> tokens,
        @Size(max = 2) List<@NotNull @Valid Option> groups,
        @Size(max = 16) List<@NotNull @Valid Example> examples,
        @Size(max = 16) List<@NotNull @Size(max = 8) List<@NotNull @Valid Cell>> table,
        @Size(max = 16) List<@NotNull @Size(max = 2000) String> cards,
        @Size(max = 32) List<@NotNull @Valid Question> questions) {

    public StepContent {
        lines = emptyIfNull(lines);
        tokens = emptyIfNull(tokens);
        groups = emptyIfNull(groups);
        examples = emptyIfNull(examples);
        table = emptyIfNull(table);
        cards = emptyIfNull(cards);
        questions = emptyIfNull(questions);
    }

    private static <T> List<T> emptyIfNull(List<T> list) {
        return list == null ? List.of() : list;
    }

    public record Line(@Size(max = 2000) String text, @Size(max = 2000) String translation,
                       @Positive Long audioId, @Size(max = 24) List<@NotNull @Valid Option> vocabulary) {
        public Line {
            vocabulary = emptyIfNull(vocabulary);
        }
    }

    public record Option(@Size(max = 64) String id, @Size(max = 400) String text) {}
    public record Example(@Size(max = 120) String subject, @Size(max = 1000) String sentence,
                          @Size(max = 1000) String example) {}
    public record Cell(@Size(max = 600) String text, @Size(max = 64) String questionId) {}
    public enum Kind { CHOICE_ONE, FILL_BLANK, ORDERING, SELECT_TOKENS, GROUP_SORT, ERROR_CORRECTION, PERSONAL }

    public record Question(@Size(max = 64) String id, Kind kind, @Size(max = 1000) String prompt,
                           @Size(max = 32) List<@NotNull @Valid Option> options, @Positive Long audioId,
                           JsonNode answer, @Size(max = 800) String hint, @Size(max = 1600) String explanation) {
        public Question {
            options = emptyIfNull(options);
        }
    }

    public LearnerContent forLearner(java.util.function.Function<Long, String> audioUrl) {
        return new LearnerContent(title, lines.stream().map(line -> new LearnerLine(line.text(), line.translation(),
                line.audioId() == null ? null : audioUrl.apply(line.audioId()), line.vocabulary())).toList(),
                tokens, groups, examples, table, cards, questions.stream().map(q -> new LearnerQuestion(
                q.id(), q.kind(), q.prompt(), q.kind() == Kind.ORDERING ? shuffled(q) : q.options(), q.audioId() == null ? null : audioUrl.apply(q.audioId()),
                q.audioId() != null)).toList());
    }

    /** Xáo ổn định theo băm, tải lại vẫn cùng thứ tự. */
    private static List<Option> shuffled(Question q) {
        return q.options().stream().sorted(java.util.Comparator.comparingInt(o -> (q.id() + o.text()).hashCode())).toList();
    }

    public record LearnerContent(String title, List<LearnerLine> lines, List<Option> tokens, List<Option> groups,
                                 List<Example> examples, List<List<Cell>> table, List<String> cards,
                                 List<LearnerQuestion> questions) {}
    public record LearnerLine(String text, String translation, String audioUrl, List<Option> vocabulary) {}
    public record LearnerQuestion(String id, Kind kind, String prompt, List<Option> options, String audioUrl,
                                  boolean requiresAudio) {}
}
