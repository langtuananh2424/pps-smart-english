package com.pps.smartenglish.catalog.steps;

import static com.pps.smartenglish.catalog.steps.StepContent.Kind.*;

import com.pps.smartenglish.catalog.steps.StepContent.Kind;
import com.pps.smartenglish.catalog.steps.StepContent.Question;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

@Component
public class StepStrategies {

    private interface Strategy {
        boolean complete(StepContent c);
    }

    private final Map<StepType, Strategy> strategies = new EnumMap<>(Map.of(
            StepType.SCENARIO, new Scenario(),
            StepType.PATTERN_HUNT, new PatternHunt(),
            StepType.GROUP_SORT, new GroupSort(),
            StepType.RULE, new Rule(),
            StepType.ERROR_CORRECTION, new ErrorCorrection(),
            StepType.QUICK_PRACTICE, new QuickPractice(),
            StepType.REAL_USE, new RealUse(),
            StepType.RECAP, new Recap(),
            StepType.BILINGUAL_READING, new BilingualReading()));

    public boolean complete(StepType type, StepContent content) {
        Set<String> ids = new HashSet<>();
        return content.questions().stream().allMatch(q -> text(q.id()) && ids.add(q.id())
                && q.kind() != null && text(q.prompt()) && StepAnswers.validKey(content, q))
                && strategies.get(type).complete(content);
    }

    static boolean text(String value) {
        return value != null && !value.isBlank();
    }

    static boolean options(List<StepContent.Option> values) {
        Set<String> ids = new HashSet<>();
        return !values.isEmpty() && values.stream()
                .allMatch(o -> text(o.id()) && text(o.text()) && ids.add(o.id()));
    }

    private static boolean questions(StepContent content, Kind... allowed) {
        Set<Kind> kinds = Set.of(allowed);
        return !content.questions().isEmpty() && content.questions().stream().allMatch(q -> kinds.contains(q.kind()));
    }

    private static class Scenario implements Strategy {
        @Override public boolean complete(StepContent c) {
            return !c.lines().isEmpty() && c.lines().stream().allMatch(l -> text(l.text())
                    && (l.vocabulary().isEmpty() || options(l.vocabulary())))
                    && c.questions().size() == 1 && questions(c, CHOICE_ONE, FILL_BLANK);
        }
    }

    private static class PatternHunt implements Strategy {
        @Override public boolean complete(StepContent c) {
            return options(c.tokens()) && questions(c, SELECT_TOKENS);
        }
    }

    private static class GroupSort implements Strategy {
        @Override public boolean complete(StepContent c) {
            return c.groups().size() == 2 && options(c.groups()) && questions(c, GROUP_SORT);
        }
    }

    private static class Rule implements Strategy {
        @Override public boolean complete(StepContent c) {
            boolean hasExamples = !c.examples().isEmpty() && c.examples().stream()
                    .allMatch(e -> text(e.subject()) && text(e.sentence()));
            if (c.table().isEmpty()) {
                return hasExamples && c.questions().isEmpty();
            }
            int width = c.table().getFirst().size();
            Set<String> blanks = new HashSet<>();
            boolean validTable = width > 0 && c.table().stream().allMatch(row -> row.size() == width
                    && row.stream().allMatch(cell -> text(cell.questionId())
                    ? !text(cell.text()) && blanks.add(cell.questionId()) : text(cell.text())));
            return (c.examples().isEmpty() || hasExamples) && validTable
                    && c.questions().stream().allMatch(q -> q.kind() == FILL_BLANK)
                    && blanks.equals(c.questions().stream().map(Question::id).collect(Collectors.toSet()));
        }
    }

    private static class ErrorCorrection implements Strategy {
        @Override public boolean complete(StepContent c) {
            return questions(c, ERROR_CORRECTION);
        }
    }

    private static class QuickPractice implements Strategy {
        @Override public boolean complete(StepContent c) {
            return questions(c, CHOICE_ONE, FILL_BLANK, ORDERING);
        }
    }

    private static class RealUse implements Strategy {
        @Override public boolean complete(StepContent c) {
            return questions(c, PERSONAL);
        }
    }

    private static class Recap implements Strategy {
        @Override public boolean complete(StepContent c) {
            return !c.cards().isEmpty() && c.cards().stream().allMatch(StepStrategies::text) && c.questions().isEmpty();
        }
    }

    private static class BilingualReading implements Strategy {
        @Override public boolean complete(StepContent c) {
            return !c.lines().isEmpty() && c.lines().stream().allMatch(l -> text(l.text()) && text(l.translation()))
                    && c.questions().isEmpty();
        }
    }
}
