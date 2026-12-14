package com.pps.smartenglish.exercise.bulk;

import com.pps.smartenglish.exercise.bulk.PlanModel.Action;
import com.pps.smartenglish.exercise.bulk.PlanModel.Entry;
import com.pps.smartenglish.exercise.bulk.PlanModel.GroupWork;
import com.pps.smartenglish.exercise.bulk.PlanModel.Plan;
import com.pps.smartenglish.exercise.bulk.PlanModel.QuestionWork;
import com.pps.smartenglish.exercise.domain.GrammarElement;
import com.pps.smartenglish.exercise.domain.Question;
import com.pps.smartenglish.exercise.domain.QuestionBank;
import com.pps.smartenglish.exercise.domain.QuestionGroup;
import com.pps.smartenglish.exercise.dto.BankPackage;
import com.pps.smartenglish.exercise.repository.QuestionGroupRepository;
import com.pps.smartenglish.exercise.repository.QuestionRepository;
import com.pps.smartenglish.exercise.service.CmsGroupService.Prepared;
import com.pps.smartenglish.exercise.service.GroupLayoutCheck;
import com.pps.smartenglish.exercise.service.GroupLayoutCheck.Member;
import com.pps.smartenglish.shared.error.ApiException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * Kiểm cả gói mà không ghi gì (D-195): giới hạn, khóa, Phần/Nhóm/Câu bằng bộ luật CMS, quan hệ cha con, kiểm chéo layout của câu với
 * nhóm (kể cả nhóm mới chưa lưu) và hành động Tạo/Cập nhật/Bỏ qua theo khóa. Chỉ tin key trong phạm vi bộ đích, không tin id.
 */
@Component
class PackagePlanner {

    static final String GROUP_USED = "Nhóm có câu đã có học viên làm: không đổi bài đọc, audio, bố cục, video";

    private final GroupPlanner groupPlanner;
    private final QuestionPlanner questionPlanner;
    private final QuestionGroupRepository groups;
    private final QuestionRepository questions;
    private final GroupLayoutCheck layoutCheck;
    private final ImportProperties props;

    PackagePlanner(GroupPlanner groupPlanner, QuestionPlanner questionPlanner, QuestionGroupRepository groups, QuestionRepository questions,
                   GroupLayoutCheck layoutCheck, ImportProperties props) {
        this.groupPlanner = groupPlanner;
        this.questionPlanner = questionPlanner;
        this.groups = groups;
        this.questions = questions;
        this.layoutCheck = layoutCheck;
        this.props = props;
    }

    /** Một Phần/Nhóm theo khóa: của gói (work) hoặc đã có trong bộ (db); effective là nội dung sau nhập. */
    private record Ref(String key, GroupWork work, QuestionGroup db, Prepared effective) {

        boolean hasParent() {
            return work != null ? work.partKey != null : db.getPartId() != null;
        }

        boolean broken() {
            return work != null && !work.entry.valid();
        }
    }

    Plan plan(QuestionBank bank, BankPackage pkg, Set<String> skipRefs, PlanModel.Source source, Map<String, GrammarElement> elements) {
        PackageJson.requireFormat(pkg);
        if (pkg.questionList().size() > props.maxRows()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "import_too_many_rows", "Tối đa " + props.maxRows() + " câu mỗi lần nhập");
        }
        if (pkg.partList().size() + pkg.groupList().size() > props.maxGroups()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "import_too_many_groups", "Tối đa " + props.maxGroups() + " Phần và Nhóm mỗi lần nhập");
        }
        var plan = new Plan();
        groupPlanner.plan(bank, pkg, plan, skipRefs, source.keysRequired, new HashMap<>());
        questionPlanner.plan(bank, pkg.questionList(), plan, skipRefs, source, elements);
        Map<String, Ref> index = index(bank, plan);
        resolveParents(plan, index);
        decideGroups(plan, index);
        checkQuestionGroups(bank, plan, index);
        cascade(plan);
        return plan;
    }

    private Map<String, Ref> index(QuestionBank bank, Plan plan) {
        Map<String, Ref> index = new LinkedHashMap<>();
        for (var list : List.of(plan.parts, plan.groups)) {
            for (GroupWork w : list) {
                if (w.entry.key != null && w.prepared != null) {
                    index.putIfAbsent(w.entry.key, new Ref(w.entry.key, w, w.existing, w.prepared));
                }
            }
        }
        Set<String> missing = new HashSet<>();
        plan.groups.forEach(w -> addMissing(missing, index, w.partKey));
        plan.questions.forEach(q -> addMissing(missing, index, blank(q.item.group())));
        if (!missing.isEmpty()) {
            groups.findByBankIdAndExternalKeyIn(bank.getId(), missing)
                    .forEach(g -> index.put(g.getExternalKey(), new Ref(g.getExternalKey(), null, g, Prepared.of(g))));
        }
        return index;
    }

    private static void addMissing(Set<String> missing, Map<String, Ref> index, String key) {
        if (key != null && !index.containsKey(key)) {
            missing.add(key);
        }
    }

    /** Nhóm trỏ tới Phần: phải có, thuộc bộ này (tra theo khóa trong bộ), cùng một cấp và nhóm đã có con không được thành nhóm con. */
    private void resolveParents(Plan plan, Map<String, Ref> index) {
        for (GroupWork w : plan.groups) {
            if (w.partKey == null || !w.entry.valid()) {
                continue;
            }
            Ref parent = index.get(w.partKey);
            if (parent == null && brokenKey(plan.parts, w.partKey)) {
                continue; // Phần trong gói có lỗi: cascade báo "Phần X có lỗi nên nhóm này bị bỏ"
            }
            if (parent == null) {
                w.entry.error("part", plan.excludedKeys.contains(w.partKey) ? "Phần " + w.partKey + " bị bỏ qua"
                        : "Không tìm thấy Phần có khóa " + w.partKey);
            } else if (parent.hasParent() || w.partKey.equals(w.entry.key)) {
                w.entry.error("part", "Chỉ một cấp: Phần không nằm trong Phần khác");
            } else if (w.existing != null && groups.existsByPartId(w.existing.getId())) {
                w.entry.error("part", "Nhóm đang là Phần có nhóm con, không gắn vào Phần khác được");
            }
        }
    }

    private void decideGroups(Plan plan, Map<String, Ref> index) {
        Map<Long, String> keyById = new HashMap<>();
        Set<Long> parentIds = new HashSet<>();
        for (var list : List.of(plan.parts, plan.groups)) {
            list.stream().filter(w -> w.existing != null && w.existing.getPartId() != null).forEach(w -> parentIds.add(w.existing.getPartId()));
        }
        groups.findAllById(parentIds).forEach(g -> keyById.put(g.getId(), g.getExternalKey()));
        for (var list : List.of(plan.parts, plan.groups)) {
            for (GroupWork w : list) {
                if (!w.entry.valid() || w.prepared == null) {
                    continue;
                }
                if (w.existing == null) {
                    w.entry.action = Action.CREATE;
                    continue;
                }
                boolean sameParent = Objects.equals(w.partKey, keyById.get(w.existing.getPartId()));
                Prepared old = Prepared.of(w.existing);
                if (old.equals(w.prepared) && sameParent) {
                    w.entry.action = Action.SKIP;
                } else if (!old.sameLearnerContent(w.prepared) && hasUsedQuestions(w.existing)) {
                    w.entry.error("group", GROUP_USED);
                } else {
                    w.entry.action = Action.UPDATE;
                }
            }
        }
    }

    private boolean hasUsedQuestions(QuestionGroup g) {
        List<Long> ids = new ArrayList<>(List.of(g.getId()));
        groups.findByPartId(g.getId()).forEach(c -> ids.add(c.getId()));
        List<Long> qs = questions.findIdsByGroupIdIn(ids);
        return !qs.isEmpty() && !questions.usedQuestionIds(qs).isEmpty();
    }

    /** Câu không nhóm: kiểm tại chỗ. Câu có nhóm: gom theo nhóm rồi kiểm với nhóm ảo (bản nháp) cùng các câu đang lưu trong nhóm. */
    private void checkQuestionGroups(QuestionBank bank, Plan plan, Map<String, Ref> index) {
        Map<String, List<QuestionWork>> byGroup = new LinkedHashMap<>();
        for (QuestionWork q : plan.questions) {
            if (q.prepared == null || !q.entry.valid() || q.entry.action == Action.SKIP) {
                continue;
            }
            var d = q.prepared.draft();
            String gk = blank(q.item.group());
            if (gk == null) {
                try {
                    layoutCheck.checkQuestion(q.prepared.type(), d.variant(), d.payload(), d.answerKey(), null, null, q.item.sortOrder());
                } catch (ApiException e) {
                    addErrors(q.entry, e);
                }
            } else if (!index.containsKey(gk) && (brokenKey(plan.parts, gk) || brokenKey(plan.groups, gk))) {
                continue; // nhóm trong gói có lỗi: cascade báo "Nhóm X có lỗi nên câu này bị bỏ" thay vì "không tìm thấy"
            } else if (!index.containsKey(gk)) {
                q.entry.error("group", plan.excludedKeys.contains(gk) ? "Nhóm " + gk + " bị bỏ qua" : "Không tìm thấy nhóm có khóa " + gk);
            } else {
                byGroup.computeIfAbsent(gk, k -> new ArrayList<>()).add(q);
            }
        }
        Set<String> packageKeys = new HashSet<>();
        plan.questions.forEach(q -> {
            if (q.item.key() != null) {
                packageKeys.add(q.item.key());
            }
        });
        // nhóm của gói thay đổi nội dung mà không có câu nào của gói trỏ tới vẫn phải khớp các câu đang lưu
        for (var list : List.of(plan.parts, plan.groups)) {
            list.stream().filter(w -> w.entry.valid() && w.entry.action == Action.UPDATE && w.entry.key != null)
                    .forEach(w -> byGroup.computeIfAbsent(w.entry.key, k -> new ArrayList<>()));
        }
        byGroup.forEach((gk, works) -> checkGroup(bank, index.get(gk), works, packageKeys, index));
    }

    private void checkGroup(QuestionBank bank, Ref ref, List<QuestionWork> works, Set<String> packageKeys, Map<String, Ref> index) {
        List<Member> members = new ArrayList<>();
        for (QuestionWork q : works) {
            var d = q.prepared.draft();
            members.add(new Member(q.prepared.type(), d.variant(), d.payload(), d.answerKey(), q.item.sortOrder(), q));
        }
        if (ref.db() != null) {
            for (Question q : questions.findByGroupIdAndArchivedAtIsNull(ref.db().getId())) {
                if (q.getExternalKey() == null || !packageKeys.contains(q.getExternalKey())) {
                    members.add(new Member(q.getType(), q.getVariant(), q.getPayload(), q.getAnswerKey(), q.getSortOrder(), ref.key()));
                }
            }
        }
        QuestionGroup draft = ref.effective().draft(bank.getId());
        String partKey = ref.work() != null ? ref.work().partKey : null;
        boolean hasAudio = draft.getAudioAssetId() != null
                || (partKey != null && index.containsKey(partKey) && index.get(partKey).effective().audioAssetId() != null)
                || (partKey == null && ref.work() == null && ref.db().getPartId() != null && groups.findById(ref.db().getPartId())
                        .map(p -> p.getAudioAssetId() != null).orElse(false));
        layoutCheck.checkMembers(draft, hasAudio, members).forEach((tag, error) -> {
            Entry target = tag instanceof QuestionWork qw ? qw.entry
                    : ref.work() != null ? ref.work().entry : works.isEmpty() ? null : works.get(0).entry;
            if (target != null) {
                addErrors(target, error);
            }
        });
    }

    /** Nhóm hoặc Phần lỗi thì nhóm con và câu thuộc nó cũng không nhập được: báo rõ thay vì để người dùng đoán. */
    private void cascade(Plan plan) {
        Set<String> bad = new HashSet<>();
        plan.parts.stream().filter(w -> !w.entry.valid() && w.entry.key != null).forEach(w -> bad.add(w.entry.key));
        for (GroupWork w : plan.groups) {
            if (w.entry.valid() && w.partKey != null && bad.contains(w.partKey)) {
                w.entry.error("part", "Phần " + w.partKey + " có lỗi nên nhóm này bị bỏ");
            }
            if (!w.entry.valid() && w.entry.key != null) {
                bad.add(w.entry.key);
            }
        }
        for (QuestionWork q : plan.questions) {
            String gk = blank(q.item.group());
            if (q.entry.valid() && gk != null && bad.contains(gk)) {
                q.entry.error("group", "Nhóm " + gk + " có lỗi nên câu này bị bỏ");
            }
        }
    }

    /** Khóa thuộc một Phần/Nhóm có trong gói nhưng lỗi (không dựng được bản nháp nên không vào index). */
    private static boolean brokenKey(List<GroupWork> list, String key) {
        return list.stream().anyMatch(w -> key.equals(w.entry.key) && !w.entry.valid());
    }

    private static void addErrors(Entry e, ApiException ex) {
        if (ex.getDetails().isEmpty()) {
            e.error("group", ex.getMessage());
        }
        ex.getDetails().forEach((f, m) -> e.error(f, String.valueOf(m)));
    }

    private static String blank(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }
}
