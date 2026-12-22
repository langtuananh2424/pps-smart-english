package com.pps.smartenglish.exercise.bulk;

import com.pps.smartenglish.exercise.bulk.PlanModel.Action;
import com.pps.smartenglish.exercise.bulk.PlanModel.Entry;
import com.pps.smartenglish.exercise.bulk.PlanModel.Plan;
import com.pps.smartenglish.exercise.bulk.PlanModel.QuestionWork;
import com.pps.smartenglish.exercise.bulk.PlanModel.Stored;
import com.pps.smartenglish.exercise.domain.GrammarElement;
import com.pps.smartenglish.exercise.domain.Question;
import com.pps.smartenglish.exercise.domain.QuestionBank;
import com.pps.smartenglish.exercise.domain.QuestionChoice;
import com.pps.smartenglish.exercise.domain.QuestionGroup;
import com.pps.smartenglish.exercise.domain.QuestionTag;
import com.pps.smartenglish.exercise.dto.BankPackage.ChoiceItem;
import com.pps.smartenglish.exercise.dto.BankPackage.MediaItem;
import com.pps.smartenglish.exercise.dto.BankPackage.QuestionItem;
import com.pps.smartenglish.exercise.dto.CmsQuestionDtos.ChoiceInput;
import com.pps.smartenglish.exercise.dto.CmsQuestionDtos.CreateQuestion;
import com.pps.smartenglish.exercise.dto.QuestionMediaDtos.MediaInput;
import com.pps.smartenglish.exercise.repository.QuestionChoiceRepository;
import com.pps.smartenglish.exercise.repository.QuestionGroupRepository;
import com.pps.smartenglish.exercise.repository.QuestionRepository;
import com.pps.smartenglish.exercise.repository.QuestionTagRepository;
import com.pps.smartenglish.exercise.service.CmsQuestionService;
import com.pps.smartenglish.exercise.service.QuestionMediaService;
import com.pps.smartenglish.media.service.MediaService;
import com.pps.smartenglish.shared.error.ApiException;
import jakarta.validation.Validator;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import org.jsoup.nodes.Element;
import org.jsoup.nodes.Entities;
import org.springframework.stereotype.Component;

/**
 * Kiểm câu của gói bằng đúng bộ luật CMS (RowChecker -> CmsQuestionService.prepareDetached), dịch mã media thành id, ghép HTML ảnh lựa
 * chọn như CMS (D-196) và chốt hành động theo khóa: chưa có = Tạo; đã có và đổi = Cập nhật; đã có lượt làm mà đổi = lỗi (D-205); không đổi = Bỏ qua.
 * Không ghi gì vào DB. Nhóm của câu được kiểm chéo ở PackagePlanner.
 */
@Component
class QuestionPlanner {

    static final String USED_MESSAGE = "Câu đã có học viên làm, sửa trong CMS";
    /** Nhóm đích khác nhóm đang lưu: truyền vào CmsQuestionService.differs thay cho id nhóm (không id nào bằng -1). Kiểu Long để câu không nhóm (null) không bị unbox. */
    private static final Long OTHER_GROUP = -1L;

    private final Validator validator;
    private final RowChecker checker;
    private final QuestionRepository questions;
    private final QuestionChoiceRepository choices;
    private final QuestionTagRepository tags;
    private final QuestionGroupRepository groups;
    private final QuestionMediaService questionMedia;
    private final MediaService media;

    QuestionPlanner(Validator validator, RowChecker checker, QuestionRepository questions, QuestionChoiceRepository choices,
                    QuestionTagRepository tags, QuestionGroupRepository groups, QuestionMediaService questionMedia, MediaService media) {
        this.validator = validator;
        this.checker = checker;
        this.questions = questions;
        this.choices = choices;
        this.tags = tags;
        this.groups = groups;
        this.questionMedia = questionMedia;
        this.media = media;
    }

    void plan(QuestionBank bank, List<QuestionItem> items, Plan plan, Set<String> skipRefs, PlanModel.Source source,
              Map<String, GrammarElement> elements) {
        Map<String, String> seen = new HashMap<>();
        for (int i = 0; i < items.size(); i++) {
            QuestionItem item = items.get(i);
            var o = item == null ? null : item.origin();
            String ref = o != null && !source.positional ? (o.sheet() == null ? "" : o.sheet() + ":") + o.line() : "questions[" + i + "]";
            if (item == null) {
                throw new ApiException(org.springframework.http.HttpStatus.BAD_REQUEST, "import_json", "Mục rỗng tại " + ref);
            }
            if (skipRefs.contains(ref)) {
                continue;
            }
            var e = new Entry(PlanModel.Kind.QUESTION, item.key(), o != null ? o.sheet() : "questions", o != null ? o.line() : i + 1, ref);
            plan.questions.add(new QuestionWork(e, item));
            if (o != null && o.error() != null) {
                e.error(o.errorField() == null ? "row" : o.errorField(), o.error());
            } else {
                PlanSupport.checkKey(e, item.key(), source.keysRequired, seen);
            }
        }
        Map<Long, Stored> stored = load(bank.getId(), plan.questions);
        Map<String, Stored> byKey = new HashMap<>();
        stored.values().forEach(s -> byKey.put(s.question().getExternalKey(), s));
        Map<Long, String> groupKeys = groupKeys(stored.values());
        for (QuestionWork w : plan.questions) {
            if (w.item.origin() != null && w.item.origin().error() != null) {
                continue; // dòng Excel/Dán nhanh sai cú pháp: đã có lỗi, không đọc được nội dung
            }
            boolean keyBad = w.entry.errors.stream().anyMatch(x -> "key".equals(x.field())); // khóa sai: vẫn kiểm nội dung nhưng không khớp bản cũ
            check(bank, w, keyBad || w.item.key() == null ? null : byKey.get(w.item.key()), groupKeys, elements);
        }
    }

    private void check(QuestionBank bank, QuestionWork w, Stored existing, Map<Long, String> groupKeys, Map<String, GrammarElement> elements) {
        Entry e = w.entry;
        QuestionItem item = w.item;
        w.existing = existing;
        e.type = item.type();
        List<ChoiceInput> inputs = choiceInputs(e, item);
        w.media = mediaInputs(e, item);
        var req = new CreateQuestion(item.type(), item.prompt(), item.promptHtml(), null, item.payload(), item.answerKey(), inputs, item.explanation(),
                item.sortOrder(), item.tags(), item.skill(), item.instruction(), item.transcriptExcerpt(), item.variant(), item.topicTags());
        e.request = req;
        e.summary = PlanSupport.abbreviate(req.prompt() != null ? req.prompt() : String.valueOf(req.promptHtml()));
        if ("SPEAKING_REFLEX".equals(item.type())) {
            e.error("type", "Bộ phản xạ nói soạn trong CMS");
        }
        if ("REFLEX_CLIP".equals(item.type())) {
            e.error("type", "Clip phản xạ soạn trong CMS"); // D-247: đợt đầu chưa nhập hàng loạt
        }
        if (!e.errors.isEmpty() && e.errors.stream().anyMatch(x -> !"key".equals(x.field()))) {
            return; // lỗi ở bước dựng (mã media, ảnh): chưa đủ dữ liệu để kiểm tiếp
        }
        var checked = checker.check(bank, req, elements, existing == null ? null : existing.question().getPayload(), true);
        if (checked.prepared() == null) {
            checked.errors().forEach(x -> e.error(x.field(), x.message()));
            return;
        }
        w.prepared = checked.prepared();
        e.summary = PlanSupport.summary(w.prepared);
        if (existing == null) {
            return;
        }
        decide(w, existing, groupKeys);
    }

    private void decide(QuestionWork w, Stored s, Map<Long, String> groupKeys) {
        Question q = s.question();
        boolean sameGroup = Objects.equals(blank(w.item.group()), groupKeys.get(q.getGroupId()));
        int order = w.item.sortOrder() != null ? w.item.sortOrder() : q.getSortOrder();
        w.sortOrder = order;
        boolean changed = CmsQuestionService.differs(q, s.choices(), s.tagIds(), w.prepared, order, sameGroup ? q.getGroupId() : OTHER_GROUP)
                || !Objects.equals(s.media(), w.media);
        if (!changed) { // câu bị ẩn do hoàn tác lô trước: nhập lại đúng nội dung thì hiện lại, không đụng dữ liệu học viên
            w.entry.action = q.getArchivedAt() == null ? Action.SKIP : Action.UPDATE;
        } else if (s.used()) {
            w.entry.error("key", USED_MESSAGE);
        } else {
            w.entry.action = Action.UPDATE;
        }
    }

    private Map<Long, Stored> load(long bankId, List<QuestionWork> works) {
        List<String> keys = works.stream().filter(w -> w.entry.errors.stream().noneMatch(x -> "key".equals(x.field()) || "row".equals(x.field())))
                .map(w -> w.item.key()).filter(Objects::nonNull).toList();
        if (keys.isEmpty()) {
            return Map.of();
        }
        List<Question> found = questions.findByBankIdAndExternalKeyIn(bankId, keys);
        List<Long> ids = found.stream().map(Question::getId).toList();
        Map<Long, List<QuestionChoice>> ch = choices.findByQuestionIdInOrderByLabelAscIdAsc(ids).stream()
                .collect(Collectors.groupingBy(QuestionChoice::getQuestionId));
        Map<Long, Set<Long>> tg = tags.findByQuestionIdIn(ids).stream().collect(
                Collectors.groupingBy(QuestionTag::getQuestionId, Collectors.mapping(QuestionTag::getGrammarElementId, Collectors.toSet())));
        Map<Long, List<MediaInput>> md = questionMedia.stored(ids);
        Set<Long> used = new HashSet<>(ids.isEmpty() ? List.of() : questions.usedQuestionIds(ids));
        Map<Long, Stored> out = new HashMap<>();
        for (Question q : found) {
            out.put(q.getId(), new Stored(q, ch.getOrDefault(q.getId(), List.of()), tg.getOrDefault(q.getId(), Set.of()),
                    md.getOrDefault(q.getId(), List.of()), used.contains(q.getId())));
        }
        return out;
    }

    private Map<Long, String> groupKeys(java.util.Collection<Stored> stored) {
        Set<Long> ids = stored.stream().map(s -> s.question().getGroupId()).filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, String> out = new HashMap<>();
        for (QuestionGroup g : groups.findAllById(ids)) {
            out.put(g.getId(), g.getExternalKey());
        }
        return out;
    }

    /** Lựa chọn có ảnh (D-196): ghép <img data-asset-id alt data-size data-pos> trước phần chữ, đúng cách ChoiceEditor của CMS lưu. */
    private List<ChoiceInput> choiceInputs(Entry e, QuestionItem item) {
        if (item.choices() == null) {
            return null;
        }
        Map<Long, Integer> imageAt = new HashMap<>();
        List<ChoiceInput> out = new ArrayList<>();
        for (int i = 0; i < item.choices().size(); i++) {
            ChoiceItem c = item.choices().get(i);
            if (c == null) {
                out.add(null);
                continue;
            }
            String html = c.contentHtml();
            String content = c.content();
            if (c.image() != null) {
                String at = "choices[" + i + "].image";
                Long id = PlanSupport.mediaId(c.image().media());
                if (id == null) {
                    e.error(at + ".media", "Mã media phải có dạng M{số}, ví dụ M42");
                } else {
                    imageAt.put(id, i);
                }
                if (c.image().alt() == null || c.image().alt().isBlank()) {
                    e.error(at + ".alt", "Ảnh cần mô tả");
                }
                String size = c.image().size() == null ? "MD" : c.image().size();
                String pos = c.image().pos() == null ? "center" : c.image().pos();
                if (!Set.of("SM", "MD", "LG").contains(size)) {
                    e.error(at + ".size", "Chỉ nhận SM, MD hoặc LG");
                }
                if (!Set.of("center", "top", "bottom", "left", "right").contains(pos)) {
                    e.error(at + ".pos", "Chỉ nhận center, top, bottom, left hoặc right");
                }
                if (id != null && c.image().alt() != null) {
                    String text = html != null ? html : content == null ? "" : Entities.escape(content);
                    html = new Element("img").attr("data-asset-id", String.valueOf(id)).attr("alt", c.image().alt().strip())
                            .attr("data-size", size).attr("data-pos", pos).outerHtml() + text;
                    content = null;
                }
            }
            out.add(new ChoiceInput(c.label(), content, html, c.isCorrect(), c.explanation()));
        }
        var found = imageAt.isEmpty() ? Map.of() : media.files(imageAt.keySet());
        imageAt.forEach((id, i) -> {
            if (!found.containsKey(id)) {
                e.error("choices[" + i + "].image.media", "Ảnh M" + id + " không tồn tại hoặc chưa sẵn sàng");
            }
        });
        return out;
    }

    private List<MediaInput> mediaInputs(Entry e, QuestionItem item) {
        List<MediaItem> list = item.media() == null ? List.of() : item.media();
        List<MediaInput> out = new ArrayList<>();
        for (int j = 0; j < list.size(); j++) {
            MediaItem m = list.get(j);
            Long id = m == null ? null : PlanSupport.mediaId(m.media());
            if (id == null) {
                e.error("media[" + j + "].media", "Mã media phải có dạng M{số}, ví dụ M42");
                continue;
            }
            var in = new MediaInput(id, m.role(), m.size() == null ? "MD" : m.size(), m.alt());
            int at = j;
            validator.validate(in).forEach(v -> e.error("media[" + at + "]." + (v.getPropertyPath().toString().equals("displaySize") ? "size"
                    : v.getPropertyPath().toString().equals("altText") ? "alt" : v.getPropertyPath().toString()), v.getMessage()));
            out.add(in);
        }
        if (e.errors.stream().noneMatch(x -> x.field().startsWith("media["))) {
            try {
                questionMedia.check(out);
            } catch (ApiException ex) {
                e.error("media", ex.getMessage());
            }
        }
        return out;
    }

    private static String blank(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }
}
