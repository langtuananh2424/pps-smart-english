package com.pps.smartenglish.exercise.service;

import com.pps.smartenglish.exercise.api.QuestionGroupReader;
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

    QuestionGroupQueries(QuestionGroupRepository groups, AudioMediaService audio, RichText rich) {
        this.groups = groups;
        this.audio = audio;
        this.rich = rich;
    }

    @Override
    public List<Group> ofBank(long bankId, Duration audioTtl) {
        var rows = groups.findByBankIdOrderBySortOrderAscIdAsc(bankId);
        if (rows.isEmpty()) {
            return List.of();
        }
        var html = rich.render(rows.stream().map(QuestionGroup::getPassageHtml).toList());
        return rows.stream().map(g -> view(g, html, audioTtl)).toList();
    }

    private Group view(QuestionGroup g, Map<String, String> html, Duration ttl) {
        var file = g.getAudioAssetId() == null ? null : audio.ready(g.getAudioAssetId()).orElse(null);
        return new Group(g.getId(), g.getTitle(), g.getInstruction(),
                g.getPassageHtml() == null ? null : html.get(g.getPassageHtml()), g.getSortOrder(),
                file == null ? null : file.getDurationMs(), file == null ? null : audio.signedUrl(file, ttl), g.getPartId());
    }

    @Override
    public List<String> withVideoOrLayout(long bankId) {
        return groups.findByBankIdOrderBySortOrderAscIdAsc(bankId).stream().filter(g -> g.hasVideo() || g.getLayout() != null)
                .map(g -> g.getTitle() == null ? "#" + g.getId() : g.getTitle()).toList();
    }
}
