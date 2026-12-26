package com.pps.smartenglish.placement.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pps.smartenglish.exercise.domain.Question;
import com.pps.smartenglish.exercise.service.QuestionLoader;
import com.pps.smartenglish.placement.domain.PlacementAttempt;
import com.pps.smartenglish.placement.domain.PlacementStep;
import com.pps.smartenglish.placement.dto.PlacementLiveDtos.StepAnswer;
import com.pps.smartenglish.placement.dto.PlacementLiveDtos.WritingAnswer;
import com.pps.smartenglish.shared.error.ApiException;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/** Phần Viết: lưu bài, đưa vào hàng chấm; không tự chấm. */
@Component
class PlacementWritingPart implements PlacementTimedPart {

    private static final int MAX_ANSWERS = 50;

    private final QuestionLoader loader;
    private final PlacementProgress progress;
    private final ObjectMapper mapper;

    PlacementWritingPart(QuestionLoader loader, PlacementProgress progress, ObjectMapper mapper) {
        this.loader = loader;
        this.progress = progress;
        this.mapper = mapper;
    }

    @Override
    public boolean handles(String skill) {
        return PlacementParts.WRITING.equals(skill);
    }

    /** Câu bị gỡ khỏi đề trong lúc đang thi vẫn được nhận, để bài đã viết không mất; chỉ chặn câu của phần khác. */
    @Override
    public JsonNode check(PlacementAttempt a, PlacementStep step, List<StepAnswer> answers) {
        if (answers.size() > MAX_ANSWERS) {
            throw ApiException.invalid("answers", "items_max", MAX_ANSWERS);
        }
        var ids = answers.stream().map(StepAnswer::questionId).toList();
        Set<Long> other = loader.loadForHistory(a.getBankId(), ids).questions().stream()
                .filter(q -> !PlacementParts.WRITING.equals(q.getSkill())).map(Question::getId).collect(Collectors.toSet());
        var seen = new HashSet<Long>();
        var out = answers.stream().map(i -> {
            if (i.text() == null || other.contains(i.questionId()) || !seen.add(i.questionId())) {
                throw ApiException.invalid("answers", "placement_writing_question_invalid");
            }
            return new WritingAnswer(i.questionId(), i.text().replace("\u0000", "")); // jsonb không nhận NUL
        }).toList();
        return mapper.valueToTree(out);
    }

    @Override
    public void finish(PlacementAttempt a, PlacementStep step, JsonNode given, Instant now) {
        JsonNode stored = given != null ? given : step.getDraft();
        step.finish(now, stored != null ? stored : mapper.createArrayNode());
        progress.ensureGrade(a.getId(), PlacementParts.WRITING);
    }
}
