package com.pps.smartenglish.placement.service;

import com.pps.smartenglish.exercise.domain.QuestionBank;
import com.pps.smartenglish.exercise.dto.QuestionBankSkillCount;
import com.pps.smartenglish.exercise.repository.QuestionBankRepository;
import com.pps.smartenglish.exercise.repository.QuestionRepository;
import com.pps.smartenglish.exercise.service.QuestionLoader;
import com.pps.smartenglish.exercise.service.SubmissionService;
import com.pps.smartenglish.placement.domain.PlacementAttempt;
import com.pps.smartenglish.placement.domain.PlacementConfig;
import com.pps.smartenglish.placement.domain.PlacementLink;
import com.pps.smartenglish.placement.domain.PlacementStep;
import com.pps.smartenglish.placement.dto.PlacementDtos.StartRequest;
import com.pps.smartenglish.placement.dto.PlacementDtos.Started;
import com.pps.smartenglish.placement.dto.PlacementDtos.TestSummary;
import com.pps.smartenglish.placement.dto.PlacementLiveDtos.LinkTest;
import com.pps.smartenglish.placement.repository.PlacementAttemptRepository;
import com.pps.smartenglish.placement.repository.PlacementConfigRepository;
import com.pps.smartenglish.placement.repository.PlacementStepRepository;
import com.pps.smartenglish.shared.error.ApiException;
import com.pps.smartenglish.shared.ratelimit.RateLimiter;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * FR-TEST-01: bắt đầu lượt. Khách (không đăng nhập) nhận token một lần và bị giới hạn theo IP và toàn cục; học viên bị
 * giới hạn bởi số lần làm lại (D-23). Lượt qua ca thi (D-263) trừ số người của ca, không tính vào số lần làm lại và không
 * trả đề: mỗi phần lấy đề khi tới lượt. Đề đường mặc định không kèm đáp án và không có câu Viết, Nói.
 */
@Service
public class PlacementStartService {

    private static final Duration WINDOW = Duration.ofHours(1);

    private final PlacementAttemptRepository attempts;
    private final QuestionBankRepository banks;
    private final QuestionRepository questions;
    private final PlacementConfigRepository config;
    private final QuestionLoader loader;
    private final PlacementContent content;
    private final PlacementGroups groups;
    private final PlacementSubmitService submits;
    private final PlacementLinkService links;
    private final PlacementStepRepository steps;
    private final PlacementPlan planner;
    private final PlacementProgress progress;
    private final RateLimiter limiter;
    private final Clock clock;
    private final int ipLimit;
    private final int previewIpLimit;
    private final int globalLimit;

    PlacementStartService(PlacementAttemptRepository attempts, QuestionBankRepository banks, QuestionRepository questions,
                          PlacementConfigRepository config, QuestionLoader loader, PlacementContent content, PlacementGroups groups,
                          PlacementSubmitService submits, PlacementLinkService links, PlacementStepRepository steps, PlacementPlan planner,
                          PlacementProgress progress, RateLimiter limiter, Clock clock,
                          @Value("${app.placement.guest-ip-limit:100}") int ipLimit,
                          @Value("${app.placement.preview-ip-limit:600}") int previewIpLimit,
                          @Value("${app.placement.guest-global-limit:2000}") int globalLimit) {
        this.attempts = attempts;
        this.banks = banks;
        this.questions = questions;
        this.config = config;
        this.loader = loader;
        this.content = content;
        this.groups = groups;
        this.submits = submits;
        this.links = links;
        this.steps = steps;
        this.planner = planner;
        this.progress = progress;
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

    /** Đề được phép mở lượt mới; qua link thì mọi lý do không dùng được đều là link hỏng. */
    private QuestionBank openableBank(long testId, PlacementLink link) {
        if (link == null) {
            return publishedBank(testId);
        }
        links.requireUsable(link, testId);
        return banks.findById(testId).filter(b -> b.isPlacement() && QuestionBank.PUBLISHED.equals(b.getStatus()))
                .orElseThrow(PlacementLinkService::invalid);
    }

    @Transactional(readOnly = true)
    public List<TestSummary> tests(Long userId, String ip) {
        limitPreview(userId, ip);
        var published = banks.findAllByPurposeAndStatusOrderByIdAsc(QuestionBank.PLACEMENT, QuestionBank.PUBLISHED);
        if (published.isEmpty()) {
            return List.of();
        }
        var counts = questions.countActiveByBankAndSkill(published.stream().map(QuestionBank::getId).toList()).stream()
                .collect(Collectors.groupingBy(QuestionBankSkillCount::bankId));
        // đường mặc định không đếm câu Viết
        return published.stream().map(bank -> summarize(bank, counts.getOrDefault(bank.getId(), List.of()).stream()
                .filter(c -> !PlacementParts.manual(c.skill())).toList())).toList();
    }

    /** Xem trước đề của ca: tên phần, số câu, thời gian; không có nội dung. */
    @Transactional(readOnly = true)
    public LinkTest resolve(Long userId, String ip, String token) {
        limitPreview(userId, ip);
        var link = links.find(token);
        var bank = openableBank(link.getBankId(), link);
        var plan = planner.of(bank, link, questions.countActiveByBankAndSkill(List.of(bank.getId())));
        if (plan.isEmpty()) {
            throw PlacementLinkService.invalid();
        }
        return new LinkTest(bank.getId(), bank.getTitle(), bank.getPlacementKind(), link.getName(), plan);
    }

    /** Kỹ năng đề đang có câu. */
    Set<String> skillsOf(long bankId) {
        return withQuestions(questions.countActiveByBankAndSkill(List.of(bankId)));
    }

    private static Set<String> withQuestions(List<QuestionBankSkillCount> counts) {
        return counts.stream().filter(c -> c.skill() != null && PlacementParts.ALL.contains(c.skill()) && c.count() > 0)
                .map(QuestionBankSkillCount::skill).collect(Collectors.toSet());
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
        var link = req.linkToken() == null ? null : links.find(req.linkToken());
        Instant now = Instant.now(clock);
        if (userId == null) {
            QuestionBank bank = openableBank(testId, link);
            limitGuest(ip, link != null && link.getMaxUses() > 0);
            String token = PlacementTokens.generate();
            var a = newAttempt(bank, link, null, PlacementTokens.hash(token), now, contact);
            return view(a, bank, token, now);
        }
        attempts.lockUser(userId);
        var open = link == null
                ? attempts.findFirstByUserIdAndBankIdAndLinkIdIsNullAndSubmittedAtIsNullOrderByIdDesc(userId, testId)
                : attempts.findFirstByUserIdAndLinkIdAndSubmittedAtIsNullOrderByIdDesc(userId, link.getId())
                        .filter(a -> a.getBankId() == testId);
        if (open.isPresent()) {
            var a = open.get();
            // lượt theo từng phần không có đồng hồ chung: luôn nhận lại
            if (a.isStepped() || !PlacementSubmitService.pastGrace(a, now)) {
                a.contact(contact.fullName(), contact.phone());
                attempts.save(a);
                return view(a, placementBank(testId), null, now); // ca hết hạn hay đã đóng vẫn làm tiếp được
            }
            submits.autoSubmit(a.getId()); // lượt quá hạn tính là đã dùng một lần
        }
        QuestionBank bank = openableBank(testId, link);
        if (link == null) {
            long used = attempts.countByUserIdAndBankIdAndLinkIdIsNullAndSubmittedAtIsNotNull(userId, testId);
            int allowed = config.findById(PlacementConfig.ID).orElseThrow().allowedAttempts();
            if (used >= allowed) {
                throw ApiException.of(HttpStatus.CONFLICT, "placement_retakes_exhausted")
                        .details(Map.of("used", used, "allowed", allowed, "testId", testId));
            }
        }
        var a = newAttempt(bank, link, userId, null, now, contact);
        return view(a, bank, null, now);
    }

    private PlacementAttempt newAttempt(QuestionBank bank, PlacementLink link, Long userId, String tokenHash, Instant now,
                                        PlacementContact contact) {
        var a = new PlacementAttempt(bank.getId(), userId, tokenHash, now, bank.getTimeLimitSec());
        a.contact(contact.fullName(), contact.phone());
        if (link == null) {
            return attempts.save(a);
        }
        var counts = questions.countActiveByBankAndSkill(List.of(bank.getId()));
        var plan = planner.of(bank, link, counts);
        if (plan.isEmpty()) {
            throw PlacementLinkService.invalid();
        }
        links.claim(link);
        a.viaLink(link.getId(), newExamCode(), planner.listenLimit(link), plan.size() < withQuestions(counts).size());
        var saved = attempts.save(a);
        var parts = new ArrayList<PlacementStep>();
        for (var part : plan) {
            parts.add(new PlacementStep(saved.getId(), part.skill(), parts.size() + 1, part.timeLimitSec()));
        }
        steps.saveAll(parts);
        progress.advance(saved, now);
        return saved;
    }

    /** Trùng mã gần như không xảy ra (30^8); ràng buộc duy nhất trong DB là chốt cuối. */
    private String newExamCode() {
        String code;
        do {
            code = PlacementTokens.examCode();
        } while (attempts.existsByExamCode(code));
        return code;
    }

    private void limitPreview(Long userId, String ip) {
        if (userId == null) {
            limitGuestIp("placement:preview", ip, previewIpLimit);
        }
    }

    /**
     * Hai cửa sổ cố định theo giờ: theo IP, rồi toàn hệ thống (chặn xoay IP làm đầy bảng lượt). Chỉ link có số lượt được miễn
     * trần chung (người khác spam không được chặn buổi thi); link không giới hạn lượt vẫn chịu trần.
     */
    private void limitGuest(String ip, boolean cappedLink) {
        limitGuestIp("placement", ip, ipLimit);
        if (!cappedLink) {
            limiter.requireHit("placement:global", globalLimit, WINDOW, "placement:global");
        }
    }

    private void limitGuestIp(String scope, String ip, int limit) {
        String key = scope + ":ip:" + ip;
        limiter.requireHit(key, limit, WINDOW, key);
    }

    private Started view(PlacementAttempt a, QuestionBank bank, String guestToken, Instant now) {
        if (a.isStepped()) {
            return Started.live(a.getId(), guestToken);
        }
        long remaining = PlacementSubmitService.remainingSec(a, now);
        var set = PlacementParts.auto(loader.load(a.getBankId()));
        return new Started(a.getId(), guestToken, bank.getTitle(), a.getStartedAt(), a.getDeadlineAt(), a.getTimeLimitSec(),
                remaining, SubmissionService.currentDraft(a.getDraftAnswers(), set.questions()), content.questions(set, PlacementGroups.linkTtl(remaining), a.getId()),
                PlacementParts.groups(groups.of(a.getBankId(), remaining), set.questions()), false);
    }
}
