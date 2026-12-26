package com.pps.smartenglish.exercise.bulk;

import com.pps.smartenglish.exercise.domain.Question;
import com.pps.smartenglish.exercise.domain.QuestionChoice;
import com.pps.smartenglish.exercise.domain.QuestionGroup;
import com.pps.smartenglish.exercise.dto.BankPackage.QuestionItem;
import com.pps.smartenglish.exercise.dto.CmsQuestionDtos.CreateQuestion;
import com.pps.smartenglish.shared.error.Msg;
import com.pps.smartenglish.exercise.dto.QuestionMediaDtos.MediaInput;
import com.pps.smartenglish.exercise.service.CmsGroupService;
import com.pps.smartenglish.exercise.service.CmsQuestionService.Prepared;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Kết quả kiểm một gói (chưa ghi gì): mỗi mục một Entry kèm dữ liệu đã kiểm để PackageWriter ghi mà không kiểm lại. */
final class PlanModel {

    private PlanModel() {}

    enum Kind { PART, GROUP, QUESTION }

    enum Action { CREATE, UPDATE, SKIP }

    /**
     * Nguồn của gói: ROWS (Dán nhanh, hoặc xác nhận Excel gửi lại từng câu) báo vị trí "sheet:dòng"; EXCEL và JSON báo vị trí trong gói
     * ("questions[3]") để giao diện gửi lại cả gói kèm danh sách mục bỏ qua. Chỉ JSON bắt buộc khóa.
     */
    enum Source {
        ROWS(false, false), EXCEL(false, true), JSON(true, true);

        final boolean keysRequired;
        final boolean positional;

        Source(boolean keysRequired, boolean positional) {
            this.keysRequired = keysRequired;
            this.positional = positional;
        }
    }

    /** ref: vị trí để báo lỗi ("questions[3]", hoặc "sheet:dòng" với Excel/Dán nhanh). */
    static final class Entry {
        final Kind kind;
        final String key;
        final String sheet;
        final int line;
        final String ref;
        Action action = Action.CREATE;
        String type;
        String summary;
        CreateQuestion request;
        final List<Problem> errors = new ArrayList<>();

        Entry(Kind kind, String key, String sheet, int line, String ref) {
            this.kind = kind;
            this.key = key;
            this.sheet = sheet;
            this.line = line;
            this.ref = ref;
        }

        boolean valid() {
            return errors.isEmpty();
        }

        void error(String field, String code, Object... args) {
            errors.add(new Problem(field, Msg.of(code, args)));
        }

        void error(String field, Msg msg) {
            errors.add(new Problem(field, msg));
        }
    }

    /** Phần hoặc Nhóm: partKey là khóa Phần cha (chỉ ở Nhóm); existing null = tạo mới. */
    static final class GroupWork {
        final Entry entry;
        final String partKey;
        CmsGroupService.Prepared prepared;
        QuestionGroup existing;

        GroupWork(Entry entry, String partKey) {
            this.entry = entry;
            this.partKey = partKey;
        }
    }

    /** Dữ liệu đang lưu của câu khớp khóa, đọc một lần cho cả lô. */
    record Stored(Question question, List<QuestionChoice> choices, Set<Long> tagIds, List<MediaInput> media, boolean used) {}

    static final class QuestionWork {
        final Entry entry;
        final QuestionItem item;
        Prepared prepared;
        Stored existing;
        List<MediaInput> media = List.of();
        Integer sortOrder;
        /** Dòng của lô cha bị bỏ khiến câu này bị bỏ theo. */
        boolean dropped;

        QuestionWork(Entry entry, QuestionItem item) {
            this.entry = entry;
            this.item = item;
        }
    }

    static final class Plan {
        final List<GroupWork> parts = new ArrayList<>();
        final List<GroupWork> groups = new ArrayList<>();
        final List<QuestionWork> questions = new ArrayList<>();
        /** Khóa Phần/Nhóm người dùng bỏ qua: câu hoặc nhóm con trỏ tới đó bị báo lỗi thay vì "không tìm thấy". */
        final Set<String> excludedKeys = new java.util.HashSet<>();

        List<Entry> entries() {
            List<Entry> all = new ArrayList<>();
            parts.forEach(g -> all.add(g.entry));
            groups.forEach(g -> all.add(g.entry));
            questions.forEach(q -> all.add(q.entry));
            return all;
        }

        int count(Kind kind, Action action) {
            return (int) entries().stream().filter(e -> e.kind == kind && e.valid() && e.action == action).count();
        }
    }
}
