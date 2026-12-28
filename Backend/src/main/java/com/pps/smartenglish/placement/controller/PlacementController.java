package com.pps.smartenglish.placement.controller;

import com.pps.smartenglish.shared.security.LearnerApi;
import com.pps.smartenglish.exercise.dto.SubmitRequest;
import com.pps.smartenglish.placement.dto.PlacementDtos.AttemptState;
import com.pps.smartenglish.placement.dto.PlacementDtos.MyPlacement;
import com.pps.smartenglish.placement.dto.PlacementDtos.Progress;
import com.pps.smartenglish.placement.dto.PlacementDtos.Recommendation;
import com.pps.smartenglish.placement.dto.PlacementDtos.StartRequest;
import com.pps.smartenglish.placement.dto.PlacementDtos.Started;
import com.pps.smartenglish.placement.dto.PlacementDtos.Submitted;
import com.pps.smartenglish.placement.dto.PlacementDtos.TestSummary;
import com.pps.smartenglish.placement.dto.PlacementLiveDtos.LinkTest;
import com.pps.smartenglish.placement.dto.PlacementLiveDtos.ListenGrant;
import com.pps.smartenglish.placement.dto.PlacementLiveDtos.ListenProgress;
import com.pps.smartenglish.placement.dto.PlacementLiveDtos.ListenState;
import com.pps.smartenglish.placement.dto.PlacementLiveDtos.MyLive;
import com.pps.smartenglish.placement.dto.PlacementLiveDtos.ResolveRequest;
import com.pps.smartenglish.placement.dto.PlacementLiveDtos.ResumeRequest;
import com.pps.smartenglish.placement.dto.PlacementLiveDtos.Resumed;
import com.pps.smartenglish.placement.dto.PlacementLiveDtos.SpeakingPaper;
import com.pps.smartenglish.placement.dto.PlacementLiveDtos.StepAnswers;
import com.pps.smartenglish.placement.dto.PlacementLiveDtos.StepStarted;
import com.pps.smartenglish.placement.service.PlacementResultService;
import com.pps.smartenglish.placement.service.PlacementResumeService;
import com.pps.smartenglish.placement.service.PlacementSpeakingService;
import com.pps.smartenglish.placement.service.PlacementListenService;
import com.pps.smartenglish.placement.service.PlacementStepService;
import com.pps.smartenglish.placement.service.PlacementStartService;
import com.pps.smartenglish.placement.service.PlacementSubmitService;
import com.pps.smartenglish.shared.security.CurrentUser;
import com.pps.smartenglish.shared.web.ClientIp;
import com.pps.smartenglish.shared.web.PathId;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * FR-TEST-01/02, FR-GOAL-03. API làm bài mở cho khách (SecurityConfig): quyền được kiểm trong service bằng
 * user hoặc header X-Placement-Token. /api/me/* cần đăng nhập.
 */
@RestController
class PlacementController {

    private static final String TOKEN = "X-Placement-Token";

    private final PlacementStartService start;
    private final PlacementSubmitService submits;
    private final PlacementResultService results;
    private final PlacementStepService steps;
    private final PlacementListenService listening;
    private final PlacementResumeService resumes;
    private final PlacementSpeakingService speaking;

    PlacementController(PlacementStartService start, PlacementSubmitService submits, PlacementResultService results,
                        PlacementStepService steps, PlacementListenService listening, PlacementResumeService resumes, PlacementSpeakingService speaking) {
        this.start = start;
        this.submits = submits;
        this.results = results;
        this.steps = steps;
        this.listening = listening;
        this.resumes = resumes;
        this.speaking = speaking;
    }

    @GetMapping("/api/placement/tests")
    List<TestSummary> tests(Authentication auth, HttpServletRequest req) {
        return start.tests(CurrentUser.idOrNull(auth), ClientIp.of(req));
    }

    @PostMapping("/api/placement/attempts")
    @ResponseStatus(HttpStatus.CREATED)
    Started start(Authentication auth, HttpServletRequest req, @Valid @RequestBody StartRequest body) {
        return start.start(CurrentUser.idOrNull(auth), ClientIp.of(req), body);
    }

    @GetMapping("/api/placement/attempts/{id}")
    AttemptState state(@PathVariable String id, Authentication auth, @RequestHeader(value = TOKEN, required = false) String token) {
        return submits.state(attemptId(id), CurrentUser.idOrNull(auth), token);
    }

    @PutMapping("/api/placement/attempts/{id}/draft")
    Progress draft(@PathVariable String id, Authentication auth, @RequestHeader(value = TOKEN, required = false) String token,
                   @Valid @RequestBody SubmitRequest body) {
        return submits.saveDraft(attemptId(id), CurrentUser.idOrNull(auth), token, body);
    }

    /** Không gửi body = nộp theo nháp. */
    @PostMapping("/api/placement/attempts/{id}/submit")
    Submitted submit(@PathVariable String id, Authentication auth, @RequestHeader(value = TOKEN, required = false) String token,
                     @Valid @RequestBody(required = false) SubmitRequest body) {
        return submits.submit(attemptId(id), CurrentUser.idOrNull(auth), token, body);
    }

    @PostMapping("/api/placement/links/resolve")
    LinkTest resolve(Authentication auth, HttpServletRequest req, @Valid @RequestBody ResolveRequest body) {
        return start.resolve(CurrentUser.idOrNull(auth), ClientIp.of(req), body.token());
    }

    @PostMapping("/api/placement/resume")
    Resumed resume(HttpServletRequest req, @Valid @RequestBody ResumeRequest body) {
        return resumes.resume(ClientIp.of(req), body.phone(), body.code());
    }

    @LearnerApi
    @GetMapping("/api/placement/my-live")
    MyLive myLive(Authentication auth) {
        return new MyLive(results.unfinishedLink(CurrentUser.id(auth)));
    }

    @GetMapping("/api/placement/attempts/{id}/speaking")
    SpeakingPaper speaking(@PathVariable String id, Authentication auth, @RequestHeader(value = TOKEN, required = false) String token) {
        return speaking.paper(attemptId(id), CurrentUser.idOrNull(auth), token);
    }

    @PostMapping("/api/placement/attempts/{id}/speaking/finish")
    AttemptState finishSpeaking(@PathVariable String id, Authentication auth,
                                @RequestHeader(value = TOKEN, required = false) String token) {
        return steps.finishSpeaking(attemptId(id), CurrentUser.idOrNull(auth), token);
    }

    @PostMapping("/api/placement/attempts/{id}/speaking/defer")
    AttemptState deferSpeaking(@PathVariable String id, Authentication auth,
                               @RequestHeader(value = TOKEN, required = false) String token) {
        return steps.deferSpeaking(attemptId(id), CurrentUser.idOrNull(auth), token);
    }

    @GetMapping("/api/placement/attempts/{id}/listening/{groupId}")
    ListenState listenState(@PathVariable String id, @PathVariable String groupId, Authentication auth,
                            @RequestHeader(value = TOKEN, required = false) String token) {
        return listening.state(attemptId(id), CurrentUser.idOrNull(auth), token, groupId(groupId));
    }

    @PostMapping("/api/placement/attempts/{id}/listening/{groupId}/play")
    ListenGrant playAudio(@PathVariable String id, @PathVariable String groupId, Authentication auth,
                          @RequestHeader(value = TOKEN, required = false) String token) {
        return listening.play(attemptId(id), CurrentUser.idOrNull(auth), token, groupId(groupId));
    }

    @PutMapping("/api/placement/attempts/{id}/listening/{groupId}/progress")
    ListenState listenProgress(@PathVariable String id, @PathVariable String groupId, Authentication auth,
                               @RequestHeader(value = TOKEN, required = false) String token, @Valid @RequestBody ListenProgress body) {
        return listening.progress(attemptId(id), CurrentUser.idOrNull(auth), token, groupId(groupId), body);
    }

    @PostMapping("/api/placement/attempts/{id}/steps/{skill}/start")
    StepStarted startStep(@PathVariable String id, @PathVariable String skill, Authentication auth,
                          @RequestHeader(value = TOKEN, required = false) String token) {
        return steps.start(attemptId(id), CurrentUser.idOrNull(auth), token, skill);
    }

    @PutMapping("/api/placement/attempts/{id}/steps/{skill}/draft")
    Progress stepDraft(@PathVariable String id, @PathVariable String skill, Authentication auth,
                       @RequestHeader(value = TOKEN, required = false) String token, @Valid @RequestBody StepAnswers body) {
        return steps.saveDraft(attemptId(id), CurrentUser.idOrNull(auth), token, skill, body);
    }

    /** Không gửi body = nộp theo nháp. */
    @PostMapping("/api/placement/attempts/{id}/steps/{skill}/submit")
    AttemptState submitStep(@PathVariable String id, @PathVariable String skill, Authentication auth,
                            @RequestHeader(value = TOKEN, required = false) String token,
                            @Valid @RequestBody(required = false) StepAnswers body) {
        return steps.submit(attemptId(id), CurrentUser.idOrNull(auth), token, skill, body);
    }

    @LearnerApi
    @GetMapping("/api/me/placement")
    MyPlacement mine(Authentication auth) {
        return results.mine(CurrentUser.id(auth));
    }

    @LearnerApi
    @GetMapping("/api/me/recommendation")
    Recommendation recommendation(Authentication auth) {
        return results.recommendation(CurrentUser.id(auth));
    }

    private static long groupId(String raw) {
        return PathId.parse(raw, "audio_not_found");
    }

    private static long attemptId(String raw) {
        return PathId.parse(raw, "attempt_not_found");
    }
}
