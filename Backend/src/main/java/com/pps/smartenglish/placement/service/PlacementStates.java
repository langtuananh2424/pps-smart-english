package com.pps.smartenglish.placement.service;

import com.pps.smartenglish.placement.domain.PlacementAttempt;
import com.pps.smartenglish.placement.domain.PlacementLink;
import com.pps.smartenglish.placement.domain.PlacementStep;
import com.pps.smartenglish.placement.dto.PlacementDtos.AttemptState;
import com.pps.smartenglish.placement.dto.PlacementLiveDtos.Live;
import com.pps.smartenglish.placement.dto.PlacementLiveDtos.SpeakingState;
import com.pps.smartenglish.placement.dto.PlacementLiveDtos.StepView;
import com.pps.smartenglish.placement.repository.PlacementLinkRepository;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Trạng thái lượt trả cho người làm bài. Người gọi đã khóa lượt và kiểm quyền. */
@Component
class PlacementStates {

    private final PlacementProgress progress;
    private final PlacementResultService results;
    private final PlacementLinkRepository links;
    private final int refreshSec;

    PlacementStates(PlacementProgress progress, PlacementResultService results, PlacementLinkRepository links,
                    @Value("${app.placement.refresh-sec:10}") int refreshSec) {
        this.progress = progress;
        this.results = results;
        this.links = links;
        this.refreshSec = refreshSec;
    }

    AttemptState of(PlacementAttempt a, Instant now) {
        if (!a.isStepped()) {
            return a.submitted() ? new AttemptState("SUBMITTED", 0, results.of(a), null)
                    : new AttemptState("IN_PROGRESS", PlacementSubmitService.remainingSec(a, now), null, null);
        }
        var live = live(a, now);
        boolean scored = a.getSkillResults() != null && !a.getSkillResults().isEmpty();
        long remaining = live.remainingSec() == null ? 0 : live.remainingSec();
        return new AttemptState(a.submitted() ? "SUBMITTED" : "IN_PROGRESS", remaining,
                scored || a.submitted() ? results.of(a) : null, live);
    }

    private Live live(PlacementAttempt a, Instant now) {
        var steps = progress.steps(a.getId());
        Set<String> banded = progress.banded(a.getId()).keySet();
        var stage = PlacementStage.of(steps, banded);
        var current = PlacementStage.current(steps);
        boolean canDefer = stage == PlacementStage.SPEAKING && steps.stream().filter(s -> !s.finished()).count() > 1;
        return new Live(stage, a.getExamCode(), views(steps),
                stage == PlacementStage.RUNNING ? remainingSec(current, now) : null, canDefer,
                speaking(a, steps, current, banded), now, refreshSec, a.getListenLimit());
    }

    static List<StepView> views(List<PlacementStep> steps) {
        var current = PlacementStage.current(steps);
        return steps.stream().map(s -> new StepView(s.getSkill(), s.finished() ? "DONE" : s == current ? "CURRENT" : "TODO",
                s.getTimeLimitSec())).toList();
    }

    /** Link phòng chỉ đi theo lượt của ca đó, khi phần Nói tới lượt hoặc đã xong mà chưa có band. */
    private SpeakingState speaking(PlacementAttempt a, List<PlacementStep> steps, PlacementStep current, Set<String> banded) {
        boolean open = !banded.contains(PlacementParts.SPEAKING) && steps.stream()
                .anyMatch(s -> PlacementParts.SPEAKING.equals(s.getSkill()) && (s.finished() || s == current));
        return open ? new SpeakingState(links.findById(a.getLinkId()).map(PlacementLink::getRoomUrl).orElse(null)) : null;
    }

    static long remainingSec(PlacementStep step, Instant now) {
        return Math.max(0, Duration.between(now, step.getDeadlineAt()).getSeconds());
    }
}
