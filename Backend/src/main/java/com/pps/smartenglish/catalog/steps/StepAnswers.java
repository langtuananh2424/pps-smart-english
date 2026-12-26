package com.pps.smartenglish.catalog.steps;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.catalog.steps.StepContent.Option;
import com.pps.smartenglish.catalog.steps.StepContent.Question;
import com.pps.smartenglish.catalog.api.AnswerTextMatcher;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.StreamSupport;

public final class StepAnswers {
    private StepAnswers() {}

    static boolean validKey(StepContent content, Question question) {
        JsonNode key = question.answer();
        if (question.kind() == StepContent.Kind.PERSONAL) {
            return key == null || key.isNull();
        }
        if (key == null) {
            return false;
        }
        return switch (question.kind()) {
            case CHOICE_ONE -> StepStrategies.options(question.options()) && question.options().size() >= 2
                    && option(question.options(), key);
            case FILL_BLANK -> strings(key, false, 20, 250);
            case ORDERING -> StepStrategies.options(question.options()) && question.options().size() >= 2
                    && optionList(question.options(), key, true);
            case SELECT_TOKENS -> optionList(content.tokens(), key, false);
            case GROUP_SORT -> option(content.groups(), key);
            case ERROR_CORRECTION -> key.isObject() && key.size() == 2 && StepStrategies.options(question.options())
                    && option(question.options(), key.path("token")) && strings(key.path("replacements"), false, 20, 250);
            case PERSONAL -> false;
        };
    }

    public static boolean validAnswer(StepContent content, Question q, JsonNode answer) {
        if (answer == null) {
            return false;
        }
        return switch (q.kind()) {
            case CHOICE_ONE -> option(q.options(), answer);
            case FILL_BLANK -> text(answer, 250);
            case ORDERING -> optionList(q.options(), answer, true);
            case SELECT_TOKENS -> optionList(content.tokens(), answer, false);
            case GROUP_SORT -> option(content.groups(), answer);
            case ERROR_CORRECTION -> answer.isObject() && answer.size() == 2
                    && option(q.options(), answer.path("token")) && text(answer.path("replacement"), 250);
            case PERSONAL -> text(answer, 1000);
        };
    }

    /** answer đã qua validAnswer. PERSONAL không chấm, không gọi hàm này. */
    public static boolean correct(Question question, JsonNode answer, AnswerTextMatcher matcher) {
        JsonNode key = question.answer();
        return switch (question.kind()) {
            case CHOICE_ONE, GROUP_SORT -> key.equals(answer);
            case SELECT_TOKENS -> set(key).equals(set(answer));
            case FILL_BLANK -> matcher.matches(answer.textValue(), texts(key));
            // so theo chữ ghép: hai khối trùng chữ đổi chỗ vẫn đúng
            case ORDERING -> matcher.matches(joined(question, answer), List.of(joined(question, key)));
            case ERROR_CORRECTION -> key.path("token").equals(answer.path("token"))
                    && matcher.matches(answer.path("replacement").textValue(), texts(key.path("replacements")));
            case PERSONAL -> throw new IllegalArgumentException(question.kind().name());
        };
    }

    private static List<String> texts(JsonNode array) {
        return StreamSupport.stream(array.spliterator(), false).map(JsonNode::textValue).toList();
    }

    private static String joined(Question question, JsonNode ids) {
        return texts(ids).stream().map(id -> question.options().stream().filter(o -> id.equals(o.id()))
                .map(Option::text).findFirst().orElse("")).collect(Collectors.joining(" "));
    }

    private static boolean text(JsonNode value, int max) {
        return value.isTextual() && !value.textValue().isBlank() && value.textValue().length() <= max;
    }

    private static boolean option(List<Option> options, JsonNode value) {
        return text(value, 64) && options.stream().anyMatch(o -> value.textValue().equals(o.id()));
    }

    private static boolean optionList(List<Option> options, JsonNode value, boolean all) {
        return strings(value, true, options.size(), 64) && (!all || value.size() == options.size())
                && options.stream().map(Option::id).collect(Collectors.toSet()).containsAll(set(value));
    }

    private static boolean strings(JsonNode value, boolean unique, int max, int maxLen) {
        if (!value.isArray() || value.isEmpty() || value.size() > max) {
            return false;
        }
        for (JsonNode item : value) {
            if (!text(item, maxLen)) {
                return false;
            }
        }
        return !unique || set(value).size() == value.size();
    }

    private static Set<String> set(JsonNode nodes) {
        Set<String> values = new HashSet<>();
        nodes.forEach(n -> values.add(n.textValue()));
        return values;
    }
}
