package com.pps.smartenglish.placement.service;

import com.pps.smartenglish.exercise.domain.QuestionBank;
import com.pps.smartenglish.exercise.dto.QuestionBankSkillCount;
import com.pps.smartenglish.exercise.repository.QuestionBankRepository;
import com.pps.smartenglish.exercise.repository.QuestionRepository;
import com.pps.smartenglish.exercise.service.QuestionLoader;
import com.pps.smartenglish.placement.domain.PlacementAttempt;
import com.pps.smartenglish.placement.domain.PlacementConfig;
import com.pps.smartenglish.placement.domain.PlacementLink;
import com.pps.smartenglish.placement.dto.PlacementDtos.StartRequest;
import com.pps.smartenglish.placement.dto.PlacementDtos.Started;
import com.pps.smartenglish.placement.dto.PlacementDtos.TestSummary;
import com.pps.smartenglish.placement.dto.PlacementLiveDtos.LinkTest;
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
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * FR-TEST-01: bắt đầu lượt. Khách (không đăng nhập) nhận token một lần và bị giới hạn theo IP và toàn cục; học viên bị
 * giới hạn bởi số lần làm lại (D-23). Lượt qua link (D-262) trừ lượt của link và không tính vào số lần làm lại. Đề trả về
 * không kèm đáp án và không có câu Viết.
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
    private final RateLimiter limiter;
    private final Clock clock;
    private final int ipLimit;
    private final int previewIpLimit;
    private final int globalLimit;
    private final int writingSec;

    PlacementStartService(PlacementAttemptRepository attempts, QuestionBankRepository banks, QuestionRepository questions,
                          PlacementConfigRepository config, QuestionLoader loader, PlacementContent content, PlacementGroups groups,
                          PlacementSubmitService submits, PlacementLinkService links, RateLimiter limiter, Clock clock,
                          @Value("${app.placement.guest-ip-limit:100}") int ipLimit,
                          @Value("${app.placement.preview-ip-limit:600}") int previewIpLimit,
                          @Value("${app.placement.guest-global-limit:2000}") int globalLimit,
                          @Value("${app.placement.writing-minutes:60}") int writingMinutes) {
        this.attempts = attempts;
        this.banks = banks;
        this.questions = questions;
        this.config = config;
        this.loader = loader;
        this.content = content;
        this.groups = groups;
        this.submits = submits;
        this.links = links;
        this.limiter = limiter;
        this.clock = clock;
        this.ipLimit = ipLimit;
        this.previewIpLimit = previewIpLimit;
        this.globalLimit = globalLimit;
        this.writingSec = writingMinutes * 60;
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

    /** Xem trước đề gắn trong link: có cả số câu Viết, không có nội dung. */
    @Transactional(readOnly = true)
    public LinkTest resolve(Long userId, String ip, String token) {
        limitPreview(userId, ip);
        var link = links.find(token);
        var bank = openableBank(link.getBankId(), link);
        var all = questions.countActiveByBankAndSkill(List.of(bank.getId()));
        var summary = summarize(bank, all);
        long auto = all.stream().filter(c -> !PlacementParts.manual(c.skill())).mapToLong(QuestionBankSkillCount::count).sum();
        return new LinkTest(bank.getId(), bank.getTitle(), bank.getPlacementKind(), auto, bank.getTimeLimitSec(),
                summary.questionsBySkill(), hasWriting(all) ? writingSec(bank) : null);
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
            if (!PlacementSubmitService.pastGrace(a, now)) {
                a.contact(contact.fullName(), contact.phone());
                attempts.save(a);
                return view(a, placementBank(testId), null, now); // link hết hạn hay thu hồi vẫn làm tiếp được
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
        if (link != null) {
            links.claim(link);
            a.viaLink(link.getId());
            var counts = questions.countActiveByBankAndSkill(List.of(bank.getId()));
            if (hasWriting(counts)) {
                a.withWriting(writingSec(bank), newExamCode());
                if (has(counts, PlacementParts.SPEAKING)) {
                    a.withSpeaking();
                }
            }
        }
        return attempts.save(a);
    }

    private static boolean hasWriting(List<QuestionBankSkillCount> counts) {
        return has(counts, PlacementParts.WRITING);
    }

    private static boolean has(List<QuestionBankSkillCount> counts, String skill) {
        return counts.stream().anyMatch(c -> skill.equals(c.skill()) && c.count() > 0);
    }

    private int writingSec(QuestionBank bank) {
        return bank.getWritingTimeLimitSec() != null ? bank.getWritingTimeLimitSec() : writingSec;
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
        long remaining = PlacementSubmitService.remainingSec(a, now);
        var set = PlacementParts.auto(loader.load(a.getBankId()));
        return new Started(a.getId(), guestToken, bank.getTitle(), a.getStartedAt(), a.getDeadlineAt(), a.getTimeLimitSec(),
                remaining, a.getDraftAnswers(), content.questions(set, PlacementGroups.linkTtl(remaining), a.getId()),
                PlacementParts.groups(groups.of(a.getBankId(), remaining), set.questions()), a.hasWriting());
    }
}
