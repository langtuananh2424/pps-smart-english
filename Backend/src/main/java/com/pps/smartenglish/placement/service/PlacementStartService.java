package com.pps.smartenglish.placement.service;

import com.pps.smartenglish.exercise.domain.Question;
import com.pps.smartenglish.exercise.content.RichText;
import com.pps.smartenglish.exercise.domain.QuestionBank;
import com.pps.smartenglish.exercise.domain.QuestionChoice;
import com.pps.smartenglish.exercise.dto.BankResponse.QuestionView;
import com.pps.smartenglish.exercise.dto.QuestionBankSkillCount;
import com.pps.smartenglish.exercise.repository.QuestionBankRepository;
import com.pps.smartenglish.exercise.repository.QuestionRepository;
import com.pps.smartenglish.exercise.service.BankService;
import com.pps.smartenglish.exercise.service.QuestionLoader;
import com.pps.smartenglish.exercise.service.QuestionMediaService;
import com.pps.smartenglish.placement.domain.PlacementAttempt;
import com.pps.smartenglish.placement.domain.PlacementConfig;
import com.pps.smartenglish.placement.dto.PlacementDtos.QuestionOut;
import com.pps.smartenglish.placement.dto.PlacementDtos.StartRequest;
import com.pps.smartenglish.placement.dto.PlacementDtos.Started;
import com.pps.smartenglish.placement.dto.PlacementDtos.TestSummary;
import com.pps.smartenglish.placement.repository.PlacementAttemptRepository;
import com.pps.smartenglish.placement.repository.PlacementConfigRepository;
import com.pps.smartenglish.shared.error.ApiException;
import com.pps.smartenglish.shared.ratelimit.RateLimiter;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * FR-TEST-01: bắt đầu lượt. Khách (không đăng nhập) nhận token một lần và bị giới hạn theo IP và toàn cục; học viên bị
 * giới hạn bởi số lần làm lại (D-23). Đề trả về không kèm đáp án.
 */
@Service
public class PlacementStartService {

    private static final Duration WINDOW = Duration.ofHours(1);

    private final PlacementAttemptRepository attempts;
    private final QuestionBankRepository banks;
    private final QuestionRepository questions;
    private final PlacementConfigRepository config;
    private final QuestionLoader loader;
    private final QuestionMediaService media;
    private final RichText rich;
    private final PlacementGroups groups;
    private final PlacementSubmitService submits;
    private final RateLimiter limiter;
    private final Clock clock;
    private final int ipLimit;
    private final int previewIpLimit;
    private final int globalLimit;

    PlacementStartService(PlacementAttemptRepository attempts, QuestionBankRepository banks, QuestionRepository questions,
                          PlacementConfigRepository config,
                          QuestionLoader loader, QuestionMediaService media, RichText rich, PlacementGroups groups, PlacementSubmitService submits, RateLimiter limiter, Clock clock,
                          @Value("${app.placement.guest-ip-limit:100}") int ipLimit,
                          @Value("${app.placement.preview-ip-limit:600}") int previewIpLimit,
                          @Value("${app.placement.guest-global-limit:2000}") int globalLimit) {
        this.attempts = attempts;
        this.banks = banks;
        this.questions = questions;
        this.config = config;
        this.loader = loader;
        this.media = media;
        this.rich = rich;
        this.groups = groups;
        this.submits = submits;
        this.limiter = limiter;
        this.clock = clock;
        this.ipLimit = ipLimit;
        this.previewIpLimit = previewIpLimit;
        this.globalLimit = globalLimit;
    }

    private QuestionBank placementBank(long testId) {
        return banks.findById(testId).filter(QuestionBank::isPlacement)
                .orElseThrow(() -> ApiException.of(HttpStatus.NOT_FOUND, "placement_unavailable"));
    }

    private QuestionBank publishedBank(long testId) {
        QuestionBank bank = placementBank(testId);
        if (!QuestionBank.PUBLISHED.equals(bank.getStatus())) {
            throw ApiException.of(HttpStatus.NOT_FOUND, "placement_unavailable");
        }
        return bank;
    }

    @Transactional(readOnly = true)
    public List<TestSummary> tests(Long userId, String ip) {
        if (userId == null) {
            limitGuestIp("placement:preview", ip, previewIpLimit);
        }
        var published = banks.findAllByPurposeAndStatusOrderByIdAsc(QuestionBank.PLACEMENT, QuestionBank.PUBLISHED);
        if (published.isEmpty()) {
            return List.of();
        }
        var counts = questions.countActiveByBankAndSkill(published.stream().map(QuestionBank::getId).toList()).stream()
                .collect(Collectors.groupingBy(QuestionBankSkillCount::bankId));
        return published.stream().map(bank -> summarize(bank, counts.getOrDefault(bank.getId(), List.of()))).toList();
    }

    static TestSummary summarize(QuestionBank bank, List<QuestionBankSkillCount> counts) {
        long total = counts.stream().mapToLong(QuestionBankSkillCount::count).sum();
        var bySkill = counts.stream()
                .filter(count -> count.skill() != null)
                .collect(Collectors.toUnmodifiableMap(QuestionBankSkillCount::skill, QuestionBankSkillCount::count));
        return new TestSummary(bank.getId(), bank.getPlacementKind(), bank.getTitle(), total, bank.getTimeLimitSec(), bySkill);
    }

    @Transactional
    public Started start(Long userId, String ip, StartRequest req) {
        var contact = PlacementContact.of(req.fullName(), req.phone()); // trước khi đếm hạn mức
        long testId = req.testId();
        Instant now = Instant.now(clock);
        if (userId == null) {
            QuestionBank bank = publishedBank(testId);
            limitGuest(ip);
            String token = PlacementTokens.generate();
            var a = newAttempt(bank, null, PlacementTokens.hash(token), now, contact);
            return view(a, bank, token, now);
        }
        attempts.lockUser(userId);
        var open = attempts.findFirstByUserIdAndBankIdAndSubmittedAtIsNullOrderByIdDesc(userId, testId);
        if (open.isPresent()) {
            var a = open.get();
            if (!PlacementSubmitService.pastGrace(a, now)) {
                a.contact(contact.fullName(), contact.phone());
                attempts.save(a);
                return view(a, placementBank(testId), null, now);
            }
            submits.autoSubmit(a.getId()); // lượt quá hạn tính là đã dùng một lần
        }
        QuestionBank bank = publishedBank(testId);
        long used = attempts.countByUserIdAndBankIdAndSubmittedAtIsNotNull(userId, testId);
        int allowed = config.findById(PlacementConfig.ID).orElseThrow().allowedAttempts();
        if (used >= allowed) {
            throw ApiException.of(HttpStatus.CONFLICT, "placement_retakes_exhausted")
                    .details(Map.of("used", used, "allowed", allowed, "testId", testId));
        }
        var a = newAttempt(bank, userId, null, now, contact);
        return view(a, bank, null, now);
    }

    private PlacementAttempt newAttempt(QuestionBank bank, Long userId, String tokenHash, Instant now, PlacementContact contact) {
        var a = new PlacementAttempt(bank.getId(), userId, tokenHash, now, bank.getTimeLimitSec());
        a.contact(contact.fullName(), contact.phone());
        return attempts.save(a);
    }

    /** Hai cửa sổ cố định theo giờ: theo IP, rồi toàn hệ thống (chặn xoay IP làm đầy bảng lượt). */
    private void limitGuest(String ip) {
        limitGuestIp("placement", ip, ipLimit);
        limiter.requireHit("placement:global", globalLimit, WINDOW, "placement:global");
    }

    private void limitGuestIp(String scope, String ip, int limit) {
        String key = scope + ":ip:" + ip;
        limiter.requireHit(key, limit, WINDOW, key);
    }

    private Started view(PlacementAttempt a, QuestionBank bank, String guestToken, Instant now) {
        long remaining = PlacementSubmitService.remainingSec(a, now);
        Duration linkTtl = PlacementGroups.linkTtl(remaining);
        var set = loader.load(a.getBankId());
        List<Question> qs = set.questions();
        // D-134/D-135: HTML và ảnh của đề, nạp theo lô (một lần cho cả đề) như BankService.get
        var html = rich.render(Stream.concat(qs.stream().map(Question::getPromptHtml),
                set.choices().values().stream().flatMap(List::stream).map(QuestionChoice::getContentHtml)).toList(), linkTtl);
        var mediaByQuestion = media.forQuestions(qs.stream().map(Question::getId).toList(), linkTtl);
        List<QuestionView> views = BankService.questionViews(set, Map.of(), mediaByQuestion, html, a.getId());
        List<QuestionOut> out = IntStream.range(0, qs.size()).mapToObj(i -> {
            var v = views.get(i);
            return new QuestionOut(v.id(), qs.get(i).getSkill(), v.type(), v.instruction(), v.prompt(), v.promptHtml(), v.payload(), v.choices(), v.media(), v.variant(), v.groupId());
        }).toList();
        return new Started(a.getId(), guestToken, bank.getTitle(), a.getStartedAt(), a.getDeadlineAt(), a.getTimeLimitSec(),
                remaining, a.getDraftAnswers(), out, groups.of(a.getBankId(), remaining));
    }
}
