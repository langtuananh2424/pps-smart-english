package com.pps.smartenglish.exercise.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.exercise.api.QuestionGroupReader;
import com.pps.smartenglish.exercise.content.LayoutRenderer;
import com.pps.smartenglish.exercise.content.RichText;
import com.pps.smartenglish.exercise.domain.QuestionGroup;
import com.pps.smartenglish.exercise.listening.AudioMediaService;
import com.pps.smartenglish.exercise.repository.QuestionGroupRepository;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
class QuestionGroupQueries implements QuestionGroupReader {

    private final QuestionGroupRepository groups;
    private final AudioMediaService audio;
    private final RichText rich;
    private final LayoutRenderer layouts;

    QuestionGroupQueries(QuestionGroupRepository groups, AudioMediaService audio, RichText rich, LayoutRenderer layouts) {
        this.groups = groups;
        this.audio = audio;
        this.rich = rich;
        this.layouts = layouts;
    }

    @Override
    public List<Group> ofBank(long bankId, Duration linkTtl) {
        var rows = groups.findByBankIdOrderBySortOrderAscIdAsc(bankId);
        if (rows.isEmpty()) {
            return List.of();
        }
        var html = rich.render(rows.stream().map(QuestionGroup::getPassageHtml).toList(), linkTtl);
        var rendered = layouts.render(rows, linkTtl);
        return rows.stream().map(g -> view(g, html, rendered.get(g.getId()), linkTtl)).toList();
    }

    private Group view(QuestionGroup g, Map<String, String> html, JsonNode layout, Duration ttl) {
        var file = g.getAudioAssetId() == null ? null : audio.ready(g.getAudioAssetId()).orElse(null);
        return new Group(g.getId(), g.getTitle(), g.getInstruction(),
                g.getPassageHtml() == null ? null : html.get(g.getPassageHtml()), g.getSortOrder(),
                file == null ? null : file.getDurationMs(), file == null ? null : audio.signedUrl(file, ttl), g.getPartId(), layout);
    }

    @Override
    public List<String> withVideo(long bankId) {
        return groups.findByBankIdOrderBySortOrderAscIdAsc(bankId).stream().filter(QuestionGroup::hasVideo)
                .map(g -> g.getTitle() == null ? "#" + g.getId() : g.getTitle()).toList();
    }
}
