package com.pps.smartenglish.placement.service;

import com.pps.smartenglish.exercise.service.QuestionLoader;
import com.pps.smartenglish.placement.dto.PlacementLiveDtos.SpeakingPaper;
import com.pps.smartenglish.shared.error.ApiException;
import java.time.Duration;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Đề Nói cho người làm bài (17.5): mở khi phần Nói đang tới lượt hoặc đã xong. Khách không ghi âm. */
@Service
public class PlacementSpeakingService {

    private static final Duration LINK_LIFE = Duration.ofHours(1);

    private final PlacementAccess access;
    private final PlacementProgress progress;
    private final QuestionLoader loader;
    private final PlacementContent content;
    private final PlacementGroups groups;

    PlacementSpeakingService(PlacementAccess access, PlacementProgress progress, QuestionLoader loader, PlacementContent content,
                             PlacementGroups groups) {
        this.access = access;
        this.progress = progress;
        this.loader = loader;
        this.content = content;
        this.groups = groups;
    }

    @Transactional
    public SpeakingPaper paper(long id, Long userId, String token) {
        var a = access.lock(id, userId, token);
        var steps = progress.steps(a.getId());
        var current = PlacementStage.current(steps);
        if (steps.stream().noneMatch(s -> PlacementParts.SPEAKING.equals(s.getSkill()) && (s.finished() || s == current))) {
            throw ApiException.of(HttpStatus.CONFLICT, "placement_speaking_closed");
        }
        var set = PlacementParts.of(loader.load(a.getBankId()), PlacementParts.SPEAKING);
        long seconds = LINK_LIFE.toSeconds();
        return new SpeakingPaper(content.questions(set, PlacementGroups.linkTtl(seconds), a.getId()),
                PlacementParts.groups(groups.of(a.getBankId(), seconds), set.questions()));
    }
}
