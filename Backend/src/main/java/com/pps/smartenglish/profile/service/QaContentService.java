package com.pps.smartenglish.profile.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pps.smartenglish.profile.domain.QaSettings;
import com.pps.smartenglish.profile.domain.SelfLevel;
import com.pps.smartenglish.profile.dto.QaContentDtos.BandRow;
import com.pps.smartenglish.profile.dto.QaContentDtos.OptionText;
import com.pps.smartenglish.profile.dto.QaContentDtos.QaConfigView;
import com.pps.smartenglish.profile.dto.QaContentDtos.QaContent;
import com.pps.smartenglish.profile.dto.QaContentDtos.StepText;
import com.pps.smartenglish.profile.dto.QaContentDtos.UpdateQaConfig;
import com.pps.smartenglish.profile.dto.QaDtos.Goal;
import com.pps.smartenglish.profile.dto.QaDtos.Skill;
import com.pps.smartenglish.profile.dto.QaDtos.WeeklyHours;
import com.pps.smartenglish.profile.repository.QaSettingsRepository;
import com.pps.smartenglish.shared.audit.AuditRecorder;
import com.pps.smartenglish.shared.error.ApiException;
import com.pps.smartenglish.suggestion.config.SuggestionProperties;
import java.math.BigDecimal;
import java.time.Clock;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * #130 (FR-GOAL-01, FR-GOAL-03): Phòng Đào tạo sửa chữ của bộ Q&A và bảng quy đổi trình độ tự chọn sang band.
 * Mã câu trả lời cố định nên câu trả lời đã lưu không đổi nghĩa; đổi bảng quy đổi chỉ ảnh hưởng gợi ý tính từ lúc đó.
 */
@Service
public class QaContentService {

    private static final BigDecimal MAX_BAND = new BigDecimal("9.0");

    private final QaSettingsRepository repo;
    private final SuggestionProperties props;
    private final ObjectMapper mapper;
    private final AuditRecorder audit;
    private final Clock clock;

    QaContentService(QaSettingsRepository repo, SuggestionProperties props, ObjectMapper mapper, AuditRecorder audit, Clock clock) {
        this.repo = repo;
        this.props = props;
        this.mapper = mapper;
        this.audit = audit;
        this.clock = clock;
    }

    /** Chữ đang dùng cho màn Q&A (khách và học viên). */
    @Transactional(readOnly = true)
    public QaContent content() {
        return repo.findById(1).map(s -> complete(read(s.getContent(), QaContent.class))).orElse(QaDefaults.CONTENT);
    }

    @Transactional(readOnly = true)
    public QaConfigView config() {
        return repo.findById(1)
                .map(s -> new QaConfigView(complete(read(s.getContent(), QaContent.class)), bandRows(storedBands(s)), true, s.getUpdatedAt()))
                .orElseGet(() -> new QaConfigView(QaDefaults.CONTENT, bandRows(defaultBands()), false, null));
    }

    /** Band quy đổi của trình độ tự chọn; dùng cho gợi ý khóa của khách và học viên chưa làm kiểm tra đầu vào (D-56). */
    @Transactional(readOnly = true)
    public BigDecimal bandOf(SelfLevel level) {
        return repo.findById(1).map(this::storedBands).orElseGet(this::defaultBands).get(level);
    }

    @Transactional
    public QaConfigView update(long actorId, UpdateQaConfig req) {
        QaContent content = validated(req.content());
        Map<SelfLevel, BigDecimal> bands = validatedBands(req.selfLevelBand());
        var before = config();
        JsonNode contentJson = mapper.valueToTree(content);
        JsonNode bandJson = mapper.valueToTree(bands);
        var row = repo.findById(1).orElse(null);
        if (row == null) {
            repo.save(new QaSettings(contentJson, bandJson, actorId, clock.instant()));
        } else {
            row.update(contentJson, bandJson, actorId, clock.instant());
        }
        repo.flush();
        var after = config();
        audit.record("UPDATE", "QA_CONTENT", 1, before, after);
        return after;
    }

    /** Về bản mặc định. Idempotent: chưa sửa thì không ghi nhật ký. */
    @Transactional
    public QaConfigView reset() {
        if (repo.existsById(1)) {
            var before = config();
            repo.deleteById(1);
            repo.flush();
            var after = config();
            audit.record("RESET", "QA_CONTENT", 1, before, after);
            return after;
        }
        return config();
    }

    private QaContent validated(QaContent c) {
        return new QaContent(c.steps().stream().map(s -> new StepText(
                        s.topic().strip(), s.title().strip(), blank(s.description()))).toList(),
                options("selfLevels", c.selfLevels(), names(SelfLevel.values())),
                options("goals", c.goals(), names(Goal.values())),
                options("weeklyHours", c.weeklyHours(), names(WeeklyHours.values())),
                options("skills", c.skills(), names(Skill.values())));
    }

    /** Đủ mỗi mã đúng một lần, không thêm mã lạ, còn ít nhất một lựa chọn hiện. */
    private static List<OptionText> options(String field, List<OptionText> in, List<String> codes) {
        var seen = new HashSet<String>();
        for (OptionText o : in) {
            if (!codes.contains(o.code())) {
                throw ApiException.validation(field, "Mã lựa chọn không hợp lệ: " + o.code());
            }
            if (!seen.add(o.code())) {
                throw ApiException.validation(field, "Mã lựa chọn bị trùng: " + o.code());
            }
        }
        if (seen.size() != codes.size()) {
            throw ApiException.validation(field, "Thiếu lựa chọn; cần đủ " + String.join(", ", codes));
        }
        if (in.stream().noneMatch(OptionText::enabled)) {
            throw ApiException.validation(field, "Cần ít nhất một lựa chọn đang hiện");
        }
        return in.stream().map(o -> new OptionText(o.code(), o.label().strip(), blank(o.description()), o.enabled())).toList();
    }

    /** Đủ bốn trình độ, band 0–9 bước 0.5, không giảm dần theo thứ tự Mất gốc → Khá. */
    private static Map<SelfLevel, BigDecimal> validatedBands(List<BandRow> rows) {
        Map<SelfLevel, BigDecimal> out = new EnumMap<>(SelfLevel.class);
        for (BandRow r : rows) {
            if (out.containsKey(r.level())) {
                throw ApiException.validation("selfLevelBand", "Trình độ bị trùng: " + r.level());
            }
            BigDecimal b = r.band();
            if (b.signum() < 0 || b.compareTo(MAX_BAND) > 0 || b.multiply(BigDecimal.TWO).stripTrailingZeros().scale() > 0) {
                throw ApiException.validation("selfLevelBand", "Band từ 0 đến 9, bước 0.5");
            }
            out.put(r.level(), b.setScale(1));
        }
        if (out.size() != SelfLevel.values().length) {
            throw ApiException.validation("selfLevelBand", "Cần đủ band cho cả bốn trình độ");
        }
        BigDecimal prev = BigDecimal.ZERO;
        for (SelfLevel l : SelfLevel.values()) {
            if (out.get(l).compareTo(prev) < 0) {
                throw ApiException.validation("selfLevelBand", "Trình độ cao hơn không được quy đổi ra band thấp hơn");
            }
            prev = out.get(l);
        }
        return out;
    }

    /**
     * Bản đã lưu thiếu mã (enum thêm giá trị sau này) thì nối lựa chọn mặc định vào cuối; mã không còn thì bỏ.
     * Nhờ vậy màn Q&A luôn đủ lựa chọn hợp lệ dù bản lưu cũ hơn code.
     */
    private static QaContent complete(QaContent c) {
        var d = QaDefaults.CONTENT;
        return new QaContent(c.steps() == null || c.steps().size() != 4 ? d.steps() : c.steps(),
                merge(c.selfLevels(), d.selfLevels()), merge(c.goals(), d.goals()),
                merge(c.weeklyHours(), d.weeklyHours()), merge(c.skills(), d.skills()));
    }

    private static List<OptionText> merge(List<OptionText> stored, List<OptionText> defaults) {
        Set<String> valid = defaults.stream().map(OptionText::code).collect(Collectors.toSet());
        List<OptionText> out = new ArrayList<>(stored == null ? List.of() : stored.stream().filter(o -> valid.contains(o.code())).toList());
        Set<String> have = out.stream().map(OptionText::code).collect(Collectors.toSet());
        defaults.stream().filter(o -> !have.contains(o.code())).forEach(out::add);
        return out.stream().anyMatch(OptionText::enabled) ? out : defaults;
    }

    private Map<SelfLevel, BigDecimal> storedBands(QaSettings s) {
        Map<SelfLevel, BigDecimal> out = new EnumMap<>(defaultBands());
        s.getSelfLevelBand().fields().forEachRemaining(e -> {
            try {
                out.put(SelfLevel.valueOf(e.getKey()), e.getValue().decimalValue().setScale(1));
            } catch (IllegalArgumentException ignored) {
                // Trình độ đã bỏ khỏi enum: bỏ qua, dùng mặc định cho phần còn thiếu.
            }
        });
        return out;
    }

    private Map<SelfLevel, BigDecimal> defaultBands() {
        return Arrays.stream(SelfLevel.values()).collect(Collectors.toMap(Function.identity(), l -> props.bandOf(l).setScale(1),
                (a, b) -> a, () -> new EnumMap<>(SelfLevel.class)));
    }

    private static List<BandRow> bandRows(Map<SelfLevel, BigDecimal> bands) {
        return Arrays.stream(SelfLevel.values()).map(l -> new BandRow(l, bands.get(l))).toList();
    }

    private static <E extends Enum<E>> List<String> names(E[] values) {
        return Arrays.stream(values).map(Enum::name).toList();
    }

    private static String blank(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }

    private <T> T read(JsonNode node, Class<T> type) {
        try {
            return mapper.treeToValue(node, type);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("qa_settings hỏng", e);
        }
    }
}
