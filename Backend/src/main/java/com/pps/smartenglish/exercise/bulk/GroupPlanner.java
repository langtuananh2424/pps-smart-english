package com.pps.smartenglish.exercise.bulk;

import com.pps.smartenglish.exercise.bulk.PlanModel.Entry;
import com.pps.smartenglish.exercise.bulk.PlanModel.GroupWork;
import com.pps.smartenglish.exercise.bulk.PlanModel.Kind;
import com.pps.smartenglish.exercise.bulk.PlanModel.Plan;
import com.pps.smartenglish.exercise.domain.QuestionBank;
import com.pps.smartenglish.exercise.domain.QuestionGroup;
import com.pps.smartenglish.exercise.dto.BankPackage;
import com.pps.smartenglish.exercise.dto.BankPackage.GroupItem;
import com.pps.smartenglish.exercise.dto.QuestionGroupDtos.CreateGroup;
import com.pps.smartenglish.exercise.repository.QuestionGroupRepository;
import com.pps.smartenglish.exercise.service.CmsGroupService;
import com.pps.smartenglish.media.domain.MediaAsset;
import com.pps.smartenglish.media.service.MediaLibraryService;
import com.pps.smartenglish.shared.error.ApiException;
import jakarta.validation.Validator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * Kiểm Phần và Nhóm của gói bằng đúng bộ luật CMS (CmsGroupService.prepare) mà không ghi gì. Quan hệ cha con và hành động
 * Tạo/Cập nhật được chốt ở PackagePlanner vì cần nhìn cả nhóm đã có trong bộ.
 */
@Component
class GroupPlanner {

    private final Validator validator;
    private final CmsGroupService cms;
    private final QuestionGroupRepository groups;
    private final MediaLibraryService library;

    GroupPlanner(Validator validator, CmsGroupService cms, QuestionGroupRepository groups, MediaLibraryService library) {
        this.validator = validator;
        this.cms = cms;
        this.groups = groups;
        this.library = library;
    }

    void plan(QuestionBank bank, BankPackage pkg, Plan plan, Set<String> skipRefs, boolean keysRequired, Map<String, String> seenKeys) {
        Map<GroupWork, GroupItem> items = new LinkedHashMap<>();
        collect(pkg.partList(), true, plan, skipRefs, keysRequired, seenKeys, items);
        collect(pkg.groupList(), false, plan, skipRefs, keysRequired, seenKeys, items);
        List<String> keys = items.keySet().stream().filter(w -> w.entry.valid()).map(w -> w.entry.key).toList();
        Map<String, QuestionGroup> stored = new HashMap<>();
        if (!keys.isEmpty()) {
            groups.findByBankIdAndExternalKeyIn(bank.getId(), keys).forEach(g -> stored.put(g.getExternalKey(), g));
        }
        items.forEach((w, item) -> {
            if (item.origin() != null && item.origin().error() != null) {
                return;
            }
            w.existing = w.entry.valid() ? stored.get(w.entry.key) : null;
            prepare(w, item);
        });
    }

    private void collect(List<GroupItem> list, boolean part, Plan plan, Set<String> skipRefs, boolean keysRequired,
                         Map<String, String> seenKeys, Map<GroupWork, GroupItem> out) {
        for (int i = 0; i < list.size(); i++) {
            GroupItem item = list.get(i);
            String prefix = part ? "parts" : "groups";
            String ref = prefix + "[" + i + "]";
            if (item == null) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "import_json", "Mục rỗng tại " + ref);
            }
            if (skipRefs.contains(ref)) {
                if (item.key() != null) {
                    plan.excludedKeys.add(item.key());
                }
                continue;
            }
            var o = item.origin();
            Entry e = new Entry(part ? Kind.PART : Kind.GROUP, item.key(), o != null ? o.sheet() : prefix, o != null ? o.line() : i + 1, ref);
            var w = new GroupWork(e, part ? null : blank(item.part()));
            (part ? plan.parts : plan.groups).add(w);
            out.put(w, item);
            if (o != null && o.error() != null) { // dòng Excel sai cú pháp: không dựng nhóm, chỉ báo lỗi
                e.error(o.errorField() == null ? "row" : o.errorField(), o.error());
                continue;
            }
            PlanSupport.checkKey(e, item.key(), keysRequired, seenKeys);
            if (part && blank(item.part()) != null) {
                e.error("part", "Phần không nằm trong Phần khác");
            }
        }
    }

    private void prepare(GroupWork w, GroupItem item) {
        Entry e = w.entry;
        e.summary = PlanSupport.abbreviate(item.title() != null ? item.title() : item.instruction());
        final Long audio = media(e, "audio", item.audio());
        Long videoId = media(e, "video", item.video());
        String youtube = item.youtube();
        Integer videoSec = item.videoDurationSec();
        // PR 7d: mã M{id} của link YouTube trong thư viện đặt ở cột Video được hiểu là video YouTube của nhóm
        var linked = videoId == null ? java.util.Optional.<MediaAsset>empty() : library.youtube(videoId);
        if (linked.isPresent()) {
            if (youtube != null && !youtube.isBlank()) {
                e.error("video", "Nhóm chỉ có một video: bỏ bớt cột Video hoặc cột YouTube");
            }
            youtube = linked.get().getYoutubeId();
            if (videoSec == null && linked.get().getDurationMs() != null) {
                videoSec = (linked.get().getDurationMs() + 999) / 1000;
            }
            videoId = null;
        }
        final Long video = videoId;
        int sortOrder = item.sortOrder() != null ? item.sortOrder() : w.existing != null ? w.existing.getSortOrder() : 0;
        var req = new CreateGroup(item.title(), item.instruction(), item.passageHtml(), sortOrder, audio, item.transcriptHtml(), video,
                youtube, videoSec, item.layout(), null, item.playLimit());
        validator.validate(req).forEach(v -> e.error(v.getPropertyPath().toString(), v.getMessage()));
        if (!e.valid()) {
            return;
        }
        try {
            w.prepared = cms.prepare(req);
            CmsGroupService.requireChildEmpty(w.prepared, w.partKey != null);
        } catch (ApiException ex) {
            if (ex.getStatus() != HttpStatus.BAD_REQUEST && ex.getStatus() != HttpStatus.NOT_FOUND) {
                throw ex;
            }
            if (ex.getDetails().isEmpty()) { // media_not_ready và các lỗi không gắn trường: gọi tên trường media
                e.error(audio != null && video == null ? "audio" : video != null && audio == null ? "video" : "group", ex.getMessage());
            }
            ex.getDetails().forEach((f, m) -> e.error(f, String.valueOf(m)));
            w.prepared = null;
        }
    }

    /** Mã "M{id}" thành id; sai dạng là lỗi trường. Tồn tại/READY/đúng loại do CmsGroupService.prepare kiểm. */
    static Long media(Entry e, String field, String code) {
        if (code == null || code.isBlank()) {
            return null;
        }
        Long id = PlanSupport.mediaId(code);
        if (id == null) {
            e.error(field, "Mã media phải có dạng M{số}, ví dụ M42");
        }
        return id;
    }

    private static String blank(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }
}
