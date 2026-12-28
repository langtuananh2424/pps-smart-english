package com.pps.smartenglish.placement.service;

import com.pps.smartenglish.exercise.service.QuestionLoader;
import com.pps.smartenglish.placement.domain.PlacementAttempt;
import com.pps.smartenglish.placement.domain.PlacementAudioPlay;
import com.pps.smartenglish.placement.dto.PlacementDtos.GroupOut;
import com.pps.smartenglish.placement.dto.PlacementLiveDtos.ListenGrant;
import com.pps.smartenglish.placement.dto.PlacementLiveDtos.ListenProgress;
import com.pps.smartenglish.placement.dto.PlacementLiveDtos.ListenState;
import com.pps.smartenglish.placement.repository.PlacementAudioPlayRepository;
import com.pps.smartenglish.shared.error.ApiException;
import java.time.Clock;
import java.time.Instant;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Nghe theo số lần đặt ở ca thi (D-265): không tua, được tạm dừng. Link audio chỉ đưa khi phát; lần nghe dở (tạm dừng, tải lại
 * trang, đổi máy) thì phát tiếp từ chỗ đã báo, không tính thêm lần.
 */
@Service
public class PlacementListenService {

    /** Báo hết sớm hơn thời lượng một chút do làm tròn vẫn là hết. */
    private static final long END_SLACK_MS = 500;

    private final PlacementAccess access;
    private final PlacementStepService steps;
    private final PlacementAudioPlayRepository plays;
    private final QuestionLoader loader;
    private final PlacementGroups groups;
    private final Clock clock;

    PlacementListenService(PlacementAccess access, PlacementStepService steps, PlacementAudioPlayRepository plays,
                           QuestionLoader loader, PlacementGroups groups, Clock clock) {
        this.access = access;
        this.steps = steps;
        this.plays = plays;
        this.loader = loader;
        this.groups = groups;
        this.clock = clock;
    }

    @Transactional
    public ListenState state(long id, Long userId, String token, long groupId) {
        var a = open(id, userId, token);
        audio(a, groupId);
        return view(a.getListenLimit(), last(id, groupId));
    }

    @Transactional
    public ListenGrant play(long id, Long userId, String token, long groupId) {
        var a = open(id, userId, token);
        var group = audio(a, groupId);
        int limit = a.getListenLimit();
        var play = last(id, groupId);
        if (play == null || play.finished()) {
            int used = play == null ? 0 : play.getPlayNo();
            if (limit > 0 && used >= limit) {
                throw ApiException.of(HttpStatus.FORBIDDEN, "play_limit_reached", limit);
            }
            play = plays.save(new PlacementAudioPlay(id, groupId, used + 1, Instant.now(clock)));
        }
        return new ListenGrant(group.audioUrl(), limit, remaining(limit, play), play.getPositionMs());
    }

    /** Báo vị trí khi đang phát, khi tạm dừng và khi hết. */
    @Transactional
    public ListenState progress(long id, Long userId, String token, long groupId, ListenProgress req) {
        var a = open(id, userId, token);
        var group = audio(a, groupId);
        var play = last(id, groupId);
        if (play == null) {
            throw ApiException.of(HttpStatus.CONFLICT, "play_not_started");
        }
        if (!play.finished()) {
            Integer duration = group.audioDurationMs();
            play.advanceTo(duration == null ? req.positionMs() : Math.min(req.positionMs(), duration));
            if (req.ended() || (duration != null && play.getPositionMs() >= duration - END_SLACK_MS)) {
                play.finish(Instant.now(clock));
            }
            plays.save(play);
        }
        return view(a.getListenLimit(), play);
    }

    /** Lượt của ca có đặt số lần nghe. */
    private PlacementAttempt open(long id, Long userId, String token) {
        var a = access.lock(id, userId, token);
        if (a.getListenLimit() == null) { // lượt cũ nghe tự do, link có sẵn trong đề
            throw ApiException.of(HttpStatus.CONFLICT, "placement_step_closed");
        }
        return a;
    }

    /** Đoạn audio thuộc phần Nghe đang chạy của đúng đề này. */
    private GroupOut audio(PlacementAttempt a, long groupId) {
        Instant now = Instant.now(clock);
        long remaining = PlacementStates.remainingSec(steps.requireRunning(a, PlacementParts.LISTENING, now), now);
        var set = PlacementParts.of(loader.load(a.getBankId()), PlacementParts.LISTENING);
        return PlacementParts.groups(groups.of(a.getBankId(), remaining), set.questions()).stream()
                .filter(g -> g.id() == groupId && g.audioUrl() != null).findFirst()
                .orElseThrow(() -> ApiException.of(HttpStatus.NOT_FOUND, "audio_not_found"));
    }

    private PlacementAudioPlay last(long attemptId, long groupId) {
        return plays.findFirstByAttemptIdAndGroupIdOrderByPlayNoDesc(attemptId, groupId).orElse(null);
    }

    private static ListenState view(int limit, PlacementAudioPlay play) {
        boolean active = play != null && !play.finished();
        return new ListenState(limit, remaining(limit, play), play == null ? 0 : play.getPlayNo(), active ? play.getPositionMs() : 0, active);
    }

    /** Số lần còn được bắt đầu mới; null = không giới hạn. */
    private static Integer remaining(int limit, PlacementAudioPlay play) {
        return limit == 0 ? null : Math.max(0, limit - (play == null ? 0 : play.getPlayNo()));
    }
}
