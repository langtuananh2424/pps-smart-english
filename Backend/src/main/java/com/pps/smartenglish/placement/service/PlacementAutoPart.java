package com.pps.smartenglish.placement.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.pps.smartenglish.exercise.api.BankReader;
import com.pps.smartenglish.exercise.domain.Question;
import com.pps.smartenglish.exercise.dto.SubmitRequest.AnswerInput;
import com.pps.smartenglish.exercise.service.QuestionLoader;
import com.pps.smartenglish.exercise.service.QuestionSet;
import com.pps.smartenglish.exercise.service.SubmissionService;
import com.pps.smartenglish.placement.domain.PlacementAttempt;
import com.pps.smartenglish.placement.domain.PlacementStep;
import com.pps.smartenglish.placement.dto.PlacementLiveDtos.StepAnswer;
import java.time.Instant;
import java.util.List;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/** Phần tự chấm: chỉ chấm câu của kỹ năng đó rồi dồn vào skill_results của lượt. */
@Component
class PlacementAutoPart implements PlacementTimedPart {

    private final QuestionLoader loader;
    private final PlacementScorer scorer;
    private final BankReader banks;
    private final ObjectMapper mapper;

    PlacementAutoPart(QuestionLoader loader, PlacementScorer scorer, BankReader banks, ObjectMapper mapper) {
        this.loader = loader;
        this.scorer = scorer;
        this.banks = banks;
        this.mapper = mapper;
    }

    @Override
    public boolean handles(String skill) {
        return !PlacementParts.manual(skill);
    }

    @Override
    public JsonNode check(PlacementAttempt a, PlacementStep step, List<StepAnswer> answers) {
        var inputs = answers.stream().map(i -> new AnswerInput(i.questionId(), i.answer(), i.timeSpentMs())).toList();
        SubmissionService.indexAnswers(inputs, questions(a, step).questions());
        return mapper.valueToTree(inputs);
    }

    @Override
    public void finish(PlacementAttempt a, PlacementStep step, JsonNode given, Instant now) {
        var set = questions(a, step);
        var valid = set.questions().stream().map(Question::getId).collect(Collectors.toSet());
        JsonNode stored = given != null ? given : step.getDraft();
        // nháp có thể còn câu đã bị gỡ khỏi đề
        List<AnswerInput> inputs = stored == null ? List.of()
                : mapper.convertValue(stored, new TypeReference<List<AnswerInput>>() {}).stream()
                        .filter(i -> valid.contains(i.questionId())).toList();
        var kind = banks.placementBanks(List.of(a.getBankId())).get(a.getBankId()).kind();
        var scored = scorer.score(set, SubmissionService.indexAnswers(inputs, set.questions()), a.getBankId(), kind);
        ObjectNode merged = a.getSkillResults() == null ? mapper.createObjectNode() : a.getSkillResults().deepCopy();
        scored.skills().forEach((skill, result) -> merged.set(skill, mapper.valueToTree(result)));
        a.skillResults(merged);
        step.finish(now, mapper.valueToTree(inputs));
    }

    private QuestionSet questions(PlacementAttempt a, PlacementStep step) {
        return PlacementParts.of(loader.load(a.getBankId()), step.getSkill());
    }
}
