package com.pps.smartenglish.catalog.service;

import static com.pps.smartenglish.catalog.dto.SectionDtos.BANK;
import static com.pps.smartenglish.catalog.dto.SectionDtos.LESSON;

import com.pps.smartenglish.catalog.domain.Lesson;
import com.pps.smartenglish.catalog.domain.TopicSection;
import com.pps.smartenglish.catalog.dto.SectionDtos.ItemRef;
import com.pps.smartenglish.catalog.dto.SectionDtos.SaveLayout;
import com.pps.smartenglish.catalog.dto.SectionDtos.SectionInput;
import com.pps.smartenglish.catalog.dto.SectionDtos.SectionNode;
import com.pps.smartenglish.catalog.dto.SectionDtos.TopicLayout;
import com.pps.smartenglish.catalog.repository.LessonRepository;
import com.pps.smartenglish.catalog.repository.TopicRepository;
import com.pps.smartenglish.catalog.repository.TopicSectionRepository;
import com.pps.smartenglish.exercise.domain.QuestionBank;
import com.pps.smartenglish.exercise.repository.QuestionBankRepository;
import com.pps.smartenglish.shared.audit.AuditRecorder;
import com.pps.smartenglish.shared.error.ApiException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * FR-LMS-06 (D-226): lưu cả bố cục phần học của topic trong một transaction. Khóa dòng topic rồi mới so version, sau đó
 * mới đọc tập mục, nên hai người lưu cùng lúc không ghi đè nhau. Mục ghi hàng loạt bằng SQL (section_id, sort_order và
 * updated_at) vì entity không ghi hai cột này.
 */
@Service
public class CmsTopicLayoutService {

    static final int MAX_SECTIONS = 50;
    static final int MAX_ITEMS = 500;
    private static final String CHANGED = "layout_changed";
    private static final String UPDATE_LESSON =
            "update lessons set section_id = ?, sort_order = ?, updated_at = current_timestamp where id = ? and topic_id = ?";
    private static final String UPDATE_BANK =
            "update question_banks set section_id = ?, sort_order = ?, updated_at = current_timestamp where id = ? and topic_id = ?";
    private static final int[] ITEM_TYPES = {Types.BIGINT, Types.INTEGER, Types.BIGINT, Types.BIGINT};

    private final TopicRepository topics;
    private final TopicSectionRepository sections;
    private final LessonRepository lessons;
    private final QuestionBankRepository banks;
    private final JdbcTemplate jdbc;
    private final AuditRecorder audit;

    CmsTopicLayoutService(TopicRepository topics, TopicSectionRepository sections, LessonRepository lessons,
                          QuestionBankRepository banks, JdbcTemplate jdbc, AuditRecorder audit) {
        this.topics = topics;
        this.sections = sections;
        this.lessons = lessons;
        this.banks = banks;
        this.jdbc = jdbc;
        this.audit = audit;
    }

    /** Bộ bài tập là "mục" của topic khi thuộc khóa học và ở chế độ luyện tập; bộ EXAM thì không. */
    public static boolean isItem(QuestionBank b) {
        return QuestionBank.COURSE.equals(b.getPurpose()) && QuestionBank.PRACTICE.equals(b.getMode());
    }

    /**
     * sort_order cho bài giảng hoặc bộ mới không nói thứ tự: topic đã chia phần thì xếp cuối dãy chung, chưa chia thì 0.
     * Mục mới có section_id null nên rơi vào nhóm chưa xếp phần.
     */
    public int nextSortOrder(long topicId) {
        Integer next = jdbc.queryForObject("""
                select case when exists (select 1 from topic_sections where topic_id = ?) then greatest(
                    (select coalesce(max(sort_order), -1) from lessons where topic_id = ?),
                    (select coalesce(max(sort_order), -1) from question_banks
                      where topic_id = ? and purpose = 'COURSE' and mode = 'PRACTICE')) + 1 else 0 end
                """, Integer.class, topicId, topicId, topicId);
        return next == null ? 0 : next;
    }

    @Transactional
    public TopicLayout save(long topicId, SaveLayout req) {
        int version = topics.lockLayoutVersion(topicId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "topic_not_found", "Không tìm thấy topic"));
        if (req == null || req.version() == null) {
            throw ApiException.validation("version", "Thiếu version");
        }
        if (req.version() != version) {
            throw changed();
        }
        List<SectionInput> input = req.sections();
        List<ItemRef> unsectioned = req.unsectioned() == null ? List.of() : req.unsectioned();
        List<TopicSection> current = sections.findByTopicIdInOrderBySortOrderAscIdAsc(List.of(topicId));
        validate(input, unsectioned, current.stream().map(TopicSection::getId).collect(Collectors.toSet()));

        List<Lesson> topicLessons = lessons.findByTopicIdInOrderBySortOrderAscIdAsc(List.of(topicId));
        List<QuestionBank> topicBanks = banks.findByTopicIdInAndPurposeOrderByIdAsc(List.of(topicId), QuestionBank.COURSE)
                .stream().filter(CmsTopicLayoutService::isItem).toList();
        // tập mục trong body phải đúng bằng tập hiện có: thiếu, thừa hay mục của topic khác đều là bố cục đã đổi
        Set<ItemRef> existing = new HashSet<>();
        topicLessons.forEach(l -> existing.add(new ItemRef(LESSON, l.getId())));
        topicBanks.forEach(b -> existing.add(new ItemRef(BANK, b.getId())));
        if (!existing.equals(requested(input, unsectioned))) {
            throw changed();
        }

        var grouped = SectionLayout.group(current, topicLessons, topicBanks);
        var before = new TopicLayout(version, grouped.sections(), grouped.unsectioned());
        var after = write(topicId, version + 1, current, input, unsectioned);
        audit.record("UPDATE", "TOPIC_LAYOUT", topicId, before, after);
        return after;
    }

    private TopicLayout write(long topicId, int newVersion, List<TopicSection> current, List<SectionInput> input,
                              List<ItemRef> unsectioned) {
        Map<Long, TopicSection> byId = current.stream().collect(Collectors.toMap(TopicSection::getId, Function.identity()));
        List<TopicSection> kept = new ArrayList<>();
        for (int i = 0; i < input.size(); i++) {
            var in = input.get(i);
            String title = in.title().strip();
            if (in.id() == null) {
                kept.add(sections.saveAndFlush(new TopicSection(topicId, title, in.skill(), i)));
            } else {
                var s = byId.get(in.id());
                s.update(title, in.skill(), i);
                kept.add(s);
            }
        }
        sections.flush();

        List<Object[]> lessonRows = new ArrayList<>();
        List<Object[]> bankRows = new ArrayList<>();
        List<SectionNode> nodes = new ArrayList<>();
        int order = 0;
        for (int i = 0; i < input.size(); i++) {
            for (ItemRef item : orEmpty(input.get(i).items())) {
                (LESSON.equals(item.kind()) ? lessonRows : bankRows)
                        .add(new Object[] {kept.get(i).getId(), order++, item.id(), topicId});
            }
            nodes.add(new SectionNode(kept.get(i).getId(), kept.get(i).getTitle(), kept.get(i).getSkill(),
                    List.copyOf(orEmpty(input.get(i).items()))));
        }
        for (ItemRef item : unsectioned) {
            (LESSON.equals(item.kind()) ? lessonRows : bankRows).add(new Object[] {null, order++, item.id(), topicId});
        }
        jdbc.batchUpdate(UPDATE_LESSON, lessonRows, ITEM_TYPES);
        jdbc.batchUpdate(UPDATE_BANK, bankRows, ITEM_TYPES);

        // phần bị bỏ: mục của nó đã chuyển đi ở trên nên xóa được
        var keptIds = kept.stream().map(TopicSection::getId).collect(Collectors.toSet());
        sections.deleteAll(current.stream().filter(s -> !keptIds.contains(s.getId())).toList());
        sections.flush();
        jdbc.update("update topics set layout_version = ?, updated_at = current_timestamp where id = ?", newVersion, topicId);
        return new TopicLayout(newVersion, nodes, List.copyOf(unsectioned));
    }

    /** Lỗi hình dạng body (400). Phần tử rỗng, mục sai loại, trùng mục, phần của topic khác hay trùng id phần đều bị chặn. */
    private static void validate(List<SectionInput> input, List<ItemRef> unsectioned, Set<Long> currentSectionIds) {
        if (input == null) {
            throw ApiException.validation("sections", "Thiếu sections");
        }
        if (input.size() > MAX_SECTIONS) {
            throw ApiException.validation("sections", "Tối đa " + MAX_SECTIONS + " phần");
        }
        Set<Long> seenSections = new HashSet<>();
        Set<ItemRef> seenItems = new HashSet<>();
        int total = 0;
        for (var s : input) {
            if (s == null || s.title() == null || s.title().isBlank() || s.title().strip().length() > 200
                    || s.title().indexOf('\0') >= 0) { // PostgreSQL không lưu được ký tự NUL
                throw ApiException.validation("sections.title", "Tên phần không được trống và tối đa 200 ký tự");
            }
            if (s.id() != null && (!currentSectionIds.contains(s.id()) || !seenSections.add(s.id()))) {
                throw ApiException.validation("sections.id", "Phần không thuộc topic này hoặc bị lặp");
            }
            total += checkItems(orEmpty(s.items()), seenItems);
        }
        total += checkItems(unsectioned, seenItems);
        if (total > MAX_ITEMS) {
            throw ApiException.validation("items", "Tối đa " + MAX_ITEMS + " mục");
        }
    }

    private static int checkItems(List<ItemRef> items, Set<ItemRef> seen) {
        for (var item : items) {
            if (item == null || item.id() == null || !(LESSON.equals(item.kind()) || BANK.equals(item.kind()))) {
                throw ApiException.validation("items", "Mục phải có kind LESSON hoặc BANK và id");
            }
            if (!seen.add(item)) {
                throw ApiException.validation("items", "Mỗi mục chỉ xuất hiện một lần");
            }
        }
        return items.size();
    }

    private static Set<ItemRef> requested(List<SectionInput> input, List<ItemRef> unsectioned) {
        Set<ItemRef> all = new HashSet<>(unsectioned);
        input.forEach(s -> all.addAll(orEmpty(s.items())));
        return all;
    }

    private static <T> List<T> orEmpty(List<T> list) {
        return list == null ? List.of() : list;
    }

    private static ApiException changed() {
        return new ApiException(HttpStatus.CONFLICT, CHANGED, "Bố cục đã được người khác sửa. Hãy tải lại.");
    }
}
