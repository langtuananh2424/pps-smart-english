package com.pps.smartenglish.exercise.validation;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.exercise.domain.QuestionType;
import com.pps.smartenglish.exercise.domain.TopicTag;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;

/** Chọn validator theo dạng (cùng kiểu GraderRegistry). Dạng chưa có validator bị từ chối. */
@Component
public class QuestionValidators {

    private final Map<QuestionType, QuestionValidator> validators = new EnumMap<>(QuestionType.class);

    QuestionValidators(List<QuestionValidator> all) {
        all.forEach(v -> validators.put(v.type(), v));
    }

    /** payload/answerKey rỗng (null, JSON null, {}) coi như vắng mặt; trả null cho chúng. */
    public static JsonNode normalize(JsonNode n) {
        return n == null || n.isNull() || (n.isObject() && n.isEmpty()) ? null : n;
    }

    public void validate(QuestionType type, QuestionDraft draft, Set<String> grammarCodes) {
        var validator = validators.get(type);
        if (validator == null) {
            throw JsonRules.bad("type", "question_type_unsupported", type.label());
        }
        if (!type.usesChoices() && !draft.choices().isEmpty()) {
            throw JsonRules.bad("choices", "question_choices_mcq_only");
        }
        if (!type.hasVariants() && draft.variant() != null) {
            throw JsonRules.bad("variant", "question_no_variant");
        }
        validateTopicTags(draft.topicTags());
        validator.validate(draft, grammarCodes);
    }

    public static void validateTopicTags(List<String> tags) {
        if (tags == null) {
            return;
        }
        if (tags.size() > 5) {
            throw JsonRules.bad("topicTags", "question_topic_tags_max");
        }
        Set<TopicTag> seen = EnumSet.noneOf(TopicTag.class);
        for (int i = 0; i < tags.size(); i++) {
            String code = tags.get(i);
            String field = "topicTags[" + i + "]";
            TopicTag tag;
            try {
                tag = code == null ? null : TopicTag.valueOf(code);
            } catch (IllegalArgumentException e) {
                tag = null;
            }
            if (tag == null) {
                throw JsonRules.bad(field, "question_topic_tag_invalid");
            }
            if (!seen.add(tag)) {
                throw JsonRules.bad(field, "question_topic_tag_duplicate");
            }
        }
    }
}
