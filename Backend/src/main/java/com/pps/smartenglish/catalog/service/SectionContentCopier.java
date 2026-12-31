package com.pps.smartenglish.catalog.service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * FR-LMS-06 (D-232): chép nội dung của một phần sang phần mới bằng SQL theo tập, nên số câu lệnh cố định dù có bao nhiêu
 * câu hỏi. Id mới cấp trước từ sequence vào bảng tạm ánh xạ (loại, id cũ, id mới) rồi các bảng con join vào đó.
 * Bản sao luôn là DRAFT. Video, ảnh, audio dùng chung file; payload/answer_key/layout/HTML chỉ chứa id media và id
 * cục bộ trong JSON (không có id câu, nhóm, lựa chọn) nên chép nguyên văn. Chỉ chạy trong transaction của người gọi.
 */
@Component
public class SectionContentCopier {

    /** Số bản ghi đã chép (cho nhật ký). */
    public record Copied(int lessons, int banks, int groups, int questions) {}

    /** Một bảng được chép: cột chép kèm biểu thức, và cột cố ý bỏ (để test lược đồ phát hiện cột mới bị quên). */
    public record Table(String name, Map<String, String> columns, Set<String> skipped, String from) {
        String sql() {
            return "insert into " + name + " (" + String.join(", ", columns.keySet()) + ") select "
                    + String.join(", ", columns.values()) + " from " + from;
        }
    }

    private static final String MAP = "section_copy_map";
    private static final String NOW = "current_timestamp";

    private static Table table(String name, String from, Set<String> skipped, Map<String, String> over, String... same) {
        Map<String, String> cols = new LinkedHashMap<>();
        for (String c : same) {
            cols.put(c, "s." + c);
        }
        cols.putAll(over);
        return new Table(name, cols, skipped, from);
    }

    /** Điều kiện nối bảng ánh xạ: alias, loại, cột id cũ. */
    private static String mapJoin(String alias, String kind, String oldIdExpr, boolean left) {
        return (left ? " left join " : " join ") + MAP + " " + alias + " on " + alias + ".kind = '" + kind + "' and "
                + alias + ".old_id = " + oldIdExpr;
    }

    /** Các bảng chép, theo thứ tự chạy (cha trước con). dst: id phần mới. */
    public static List<Table> tables(long dst) {
        List<Table> t = new ArrayList<>();
        t.add(table("lessons", "lessons s" + mapJoin("m", "L", "s.id", false), Set.of("steps_version"),
                Map.of("id", "m.new_id", "status", "'DRAFT'", "section_id", String.valueOf(dst), "created_at", NOW, "updated_at", NOW),
                "topic_id", "principle_id", "type", "title", "video_source", "video_ref", "duration_sec", "sort_order",
                "presentation", "estimated_minutes", "learning_objective"));
        t.add(table("lesson_steps", "lesson_steps s" + mapJoin("m", "S", "s.id", false)
                + mapJoin("ml", "L", "s.lesson_id", false), Set.of("content_version"),
                Map.of("id", "m.new_id", "lesson_id", "ml.new_id"), "type", "sort_order", "content"));
        t.add(table("lesson_step_media", "lesson_step_media s" + mapJoin("m", "S", "s.step_id", false), Set.of(),
                Map.of("step_id", "m.new_id"), "media_id"));
        t.add(table("lesson_subtitles", "lesson_subtitles s" + mapJoin("m", "L", "s.lesson_id", false), Set.of("id"),
                Map.of("lesson_id", "m.new_id", "updated_at", NOW), "lang", "content", "cue_count"));
        t.add(table("lesson_glossary", "lesson_glossary s" + mapJoin("m", "L", "s.lesson_id", false), Set.of("id"),
                Map.of("lesson_id", "m.new_id", "created_at", NOW), "phrase", "phrase_key", "part_of_speech", "meaning_vi", "example", "source", "phones", "stressed_phones"));
        // lesson_id: bài giảng nằm trong phần thì trỏ bài mới, ngoài phần thì null để bản sao không chen vào bài giảng gốc
        t.add(table("question_banks", "question_banks s" + mapJoin("m", "B", "s.id", false) + mapJoin("ml", "L", "s.lesson_id", true), Set.of(),
                Map.of("id", "m.new_id", "lesson_id", "ml.new_id", "status", "'DRAFT'", "section_id", String.valueOf(dst),
                        "created_at", NOW, "updated_at", NOW),
                "topic_id", "principle_id", "title", "is_trial", "time_limit_sec", "mode", "purpose", "placement_kind", "writing_time_limit_sec", "skill_time_limits", "playback_mode", "play_limit",
                "pass_pct", "description", "skill", "level", "thumbnail_asset_id", "sort_order"));
        t.add(table("question_groups", "question_groups s" + mapJoin("m", "G", "s.id", false) + mapJoin("mb", "B", "s.bank_id", false)
                + mapJoin("mp", "G", "s.part_id", true), Set.of(),
                Map.of("id", "m.new_id", "bank_id", "mb.new_id", "part_id", "mp.new_id", "import_batch_id", "null",
                        "created_at", NOW, "updated_at", NOW),
                "sort_order", "title", "instruction", "passage_html", "audio_asset_id", "transcript_html", "video_asset_id",
                "video_youtube_id", "layout", "video_duration_sec", "play_limit", "external_key"));
        // câu đã ẩn (archived_at) không chép: lọc ở bảng ánh xạ nên các bảng con tự bỏ theo
        t.add(table("questions", "questions s" + mapJoin("m", "Q", "s.id", false) + mapJoin("mb", "B", "s.bank_id", false)
                + mapJoin("mg", "G", "s.group_id", true), Set.of(),
                Map.of("id", "m.new_id", "bank_id", "mb.new_id", "group_id", "mg.new_id", "answer_version", "1",
                        "import_batch_id", "null", "archived_at", "null", "created_at", NOW, "updated_at", NOW),
                "type", "prompt", "payload", "answer_key", "explanation", "sort_order", "skill", "instruction", "prompt_html",
                "transcript_excerpt", "prompt_hash", "variant", "topic_tags", "external_key"));
        t.add(table("question_choices", "question_choices s" + mapJoin("m", "Q", "s.question_id", false), Set.of("id"),
                Map.of("question_id", "m.new_id"), "label", "content", "is_correct", "explanation", "content_html"));
        t.add(table("question_grammar_tags", "question_grammar_tags s" + mapJoin("m", "Q", "s.question_id", false), Set.of(),
                Map.of("question_id", "m.new_id"), "grammar_element_id"));
        t.add(table("question_hints", "question_hints s" + mapJoin("m", "Q", "s.question_id", false), Set.of("id"),
                Map.of("question_id", "m.new_id"), "sort_order", "content", "detail"));
        t.add(table("question_media", "question_media s" + mapJoin("m", "Q", "s.question_id", false), Set.of("id"),
                Map.of("question_id", "m.new_id"), "asset_id", "role", "display_size", "alt_text", "sort_order"));
        t.add(table("bank_faqs", "bank_faqs s" + mapJoin("m", "B", "s.bank_id", false), Set.of("id"),
                Map.of("bank_id", "m.new_id"), "sort_order", "question", "answer"));
        t.add(table("exam_band_rules", "exam_band_rules s" + mapJoin("m", "B", "s.bank_id", false), Set.of("id"),
                Map.of("bank_id", "m.new_id"), "skill", "min_correct", "band", "min_percent"));
        // chỉ luật mặc định của bộ; luật theo bài giao (assignment_id) không chép. scope_key theo ForcedRule.ofBank
        t.add(table("forced_listening_rules", "forced_listening_rules s" + mapJoin("m", "R", "s.id", false) + mapJoin("mb", "B", "s.bank_id", false),
                Set.of("assignment_id"),
                Map.of("id", "m.new_id", "bank_id", "mb.new_id", "scope_key", "'B:' || mb.new_id", "created_at", NOW, "updated_at", NOW),
                "play_limit", "pass_pct_total", "hint_every_n", "wrong_threshold"));
        t.add(table("forced_listening_group_thresholds", "forced_listening_group_thresholds s" + mapJoin("mr", "R", "s.rule_id", false)
                + mapJoin("mg", "G", "s.group_id", false), Set.of("id"),
                Map.of("rule_id", "mr.new_id", "group_id", "mg.new_id"), "pass_pct"));
        t.add(table("flashcard_sets", "flashcard_sets s" + mapJoin("m", "F", "s.id", false), Set.of(),
                Map.of("id", "m.new_id", "status", "'DRAFT'", "section_id", String.valueOf(dst), "created_at", NOW, "updated_at", NOW),
                "topic_id", "sort_order", "title", "practice_enabled"));
        // id thẻ tự cấp: không bảng nào chép theo nó (tiến độ học viên không chép, D-232)
        t.add(table("flashcards", "flashcards s" + mapJoin("m", "F", "s.set_id", false), Set.of("id"),
                Map.of("set_id", "m.new_id"),
                "word", "part_of_speech", "pronunciation", "audio_asset_id", "meaning", "example", "image_asset_id", "sort_order"));
        return t;
    }

    /** Ánh xạ: (loại, câu lấy id cũ). Id mới lấy từ sequence của bảng tương ứng. */
    private static final String[][] MAPPINGS = {
            {"L", "lessons", "lessons_id_seq", "from lessons x where x.topic_id = %d and x.section_id = %d"},
            {"S", "lesson_steps", "lesson_steps_id_seq", "from lesson_steps x join " + MAP
                    + " l on l.kind = 'L' and l.old_id = x.lesson_id"},
            {"B", "question_banks", "question_banks_id_seq", "from question_banks x where x.topic_id = %d and x.section_id = %d"
                    + " and x.purpose = 'COURSE' and x.mode = 'PRACTICE'"
                    + " and not exists (select 1 from courses ex where ex.exam_bank_id = x.id)"
                    + " and not exists (select 1 from topics ex where ex.chapter_test_bank_id = x.id)"},
            {"F", "flashcard_sets", "flashcard_sets_id_seq", "from flashcard_sets x where x.topic_id = %d and x.section_id = %d"},
            {"G", "question_groups", "question_groups_id_seq", "from question_groups x" + " join " + MAP + " b on b.kind = 'B' and b.old_id = x.bank_id"},
            {"Q", "questions", "questions_id_seq", "from questions x join " + MAP + " b on b.kind = 'B' and b.old_id = x.bank_id"
                    + " where x.archived_at is null"},
            {"R", "forced_listening_rules", "forced_listening_rules_id_seq", "from forced_listening_rules x join " + MAP
                    + " b on b.kind = 'B' and b.old_id = x.bank_id where x.assignment_id is null"}};

    private final JdbcTemplate jdbc;

    public SectionContentCopier(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Chép mục của phần src (thuộc topic) sang phần dst đã tạo sẵn cùng topic. */
    public Copied copy(long topicId, long src, long dst) {
        jdbc.execute("create temporary table " + MAP + " (kind char(1) not null, old_id bigint not null, new_id bigint not null,"
                + " primary key (kind, old_id)) on commit drop");
        for (String[] m : MAPPINGS) {
            String from = m[3].contains("%d") ? m[3].formatted(topicId, src) : m[3];
            jdbc.update("insert into " + MAP + " select '" + m[0] + "', x.id, nextval('" + m[2] + "') " + from);
        }
        Map<String, Integer> n = new LinkedHashMap<>();
        for (Table t : tables(dst)) {
            n.put(t.name(), jdbc.update(t.sql()));
        }
        jdbc.execute("drop table " + MAP);
        return new Copied(n.get("lessons"), n.get("question_banks"), n.get("question_groups"), n.get("questions"));
    }
}
