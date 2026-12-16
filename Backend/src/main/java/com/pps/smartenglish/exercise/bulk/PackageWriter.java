package com.pps.smartenglish.exercise.bulk;

import com.pps.smartenglish.exercise.bulk.PlanModel.Action;
import com.pps.smartenglish.exercise.bulk.PlanModel.GroupWork;
import com.pps.smartenglish.exercise.bulk.PlanModel.Plan;
import com.pps.smartenglish.exercise.bulk.PlanModel.QuestionWork;
import com.pps.smartenglish.exercise.domain.QuestionBank;
import com.pps.smartenglish.exercise.domain.QuestionGroup;
import com.pps.smartenglish.exercise.repository.QuestionGroupRepository;
import com.pps.smartenglish.exercise.repository.QuestionRepository;
import com.pps.smartenglish.exercise.service.CmsGroupService;
import com.pps.smartenglish.exercise.service.CmsQuestionService;
import com.pps.smartenglish.exercise.service.GroupLayoutCheck;
import com.pps.smartenglish.exercise.service.QuestionMediaService;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * Ghi một gói đã kiểm hợp lệ (trong transaction của ImportService): Phần, rồi Nhóm, rồi Câu. Mục Cập nhật được chụp bản trước lô
 * trước khi ghi đè. Cuối cùng kiểm lại layout của mọi nhóm bị chạm (DB) như lưới an toàn; sai thì ném lỗi và cả lô rollback.
 */
@Component
class PackageWriter {

    private final CmsGroupService cmsGroups;
    private final CmsQuestionService cmsQuestions;
    private final QuestionGroupRepository groups;
    private final QuestionRepository questions;
    private final QuestionMediaService questionMedia;
    private final ImportSnapshots snapshots;
    private final GroupLayoutCheck layoutCheck;

    PackageWriter(CmsGroupService cmsGroups, CmsQuestionService cmsQuestions, QuestionGroupRepository groups, QuestionRepository questions,
                  QuestionMediaService questionMedia, ImportSnapshots snapshots, GroupLayoutCheck layoutCheck) {
        this.cmsGroups = cmsGroups;
        this.cmsQuestions = cmsQuestions;
        this.groups = groups;
        this.questions = questions;
        this.questionMedia = questionMedia;
        this.snapshots = snapshots;
        this.layoutCheck = layoutCheck;
    }

    /** Chỉ ghi mục hợp lệ và không phải Bỏ qua; người gọi đã loại mục lỗi theo chế độ. */
    void write(QuestionBank bank, long batchId, Plan plan) {
        Map<String, Long> ids = new HashMap<>();
        Set<Long> touched = new LinkedHashSet<>();
        for (var list : List.of(plan.parts, plan.groups)) {
            for (GroupWork w : list) {
                if (w.existing != null) {
                    ids.put(w.entry.key, w.existing.getId());
                }
                if (!w.entry.valid() || w.entry.action == Action.SKIP) {
                    continue;
                }
                Long partId = w.partKey == null ? null : idOf(bank, ids, w.partKey);
                QuestionGroup g;
                if (w.entry.action == Action.CREATE) {
                    g = cmsGroups.insert(bank.getId(), w.prepared, partId, w.entry.key, batchId);
                } else {
                    snapshots.saveGroup(batchId, w.existing);
                    g = cmsGroups.update(w.existing.getId(), w.prepared, partId);
                }
                ids.put(w.entry.key, g.getId());
                touched.add(g.getId());
            }
        }
        int order = questions.maxSortOrder(bank.getId());
        for (QuestionWork w : plan.questions) {
            if (!w.entry.valid() || w.entry.action == Action.SKIP) {
                continue;
            }
            String gk = w.item.group() == null || w.item.group().isBlank() ? null : w.item.group().strip();
            Long groupId = gk == null ? null : idOf(bank, ids, gk);
            if (groupId != null) {
                touched.add(groupId);
            }
            Long id;
            if (w.entry.action == Action.CREATE) {
                int sortOrder = w.item.sortOrder() != null ? w.item.sortOrder() : ++order;
                id = cmsQuestions.insert(bank, w.prepared, sortOrder, batchId, groupId, w.item.key()).getId();
                if (!w.media.isEmpty()) {
                    questionMedia.set(id, w.media);
                }
            } else {
                snapshots.saveQuestion(batchId, w.existing);
                w.existing.question().unarchive();
                id = cmsQuestions.update(w.existing.question(), w.prepared, w.sortOrder, groupId).getId();
                if (!w.media.equals(w.existing.media())) {
                    questionMedia.set(id, w.media);
                }
            }
        }
        groups.flush();
        Set<Long> checked = new HashSet<>();
        for (Long id : touched) {
            if (checked.add(id)) {
                groups.findById(id).ifPresent(layoutCheck::checkGroup);
            }
        }
    }

    /** Nhóm vừa ghi trong lô, hoặc nhóm đã có trong bộ theo khóa (không bao giờ theo id do người nhập gửi). */
    private Long idOf(QuestionBank bank, Map<String, Long> ids, String key) {
        Long id = ids.get(key);
        if (id == null) {
            id = groups.findByBankIdAndExternalKeyIn(bank.getId(), List.of(key)).stream().findFirst().map(QuestionGroup::getId).orElseThrow();
            ids.put(key, id);
        }
        return id;
    }
}
