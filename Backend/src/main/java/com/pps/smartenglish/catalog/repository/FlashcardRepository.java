package com.pps.smartenglish.catalog.repository;

import com.pps.smartenglish.catalog.api.FlashcardReader.Place;
import com.pps.smartenglish.catalog.dto.FlashcardDtos.Card;
import com.pps.smartenglish.catalog.dto.FlashcardDtos.CardInput;
import com.pps.smartenglish.catalog.dto.FlashcardDtos.Progress;
import com.pps.smartenglish.catalog.dto.FlashcardDtos.Summary;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class FlashcardRepository {

    private static final String SET_COLUMNS = "id, topic_id, section_id, sort_order, title, status, practice_enabled";
    private static final String CARD_COLUMNS =
            "f.id, f.word, f.part_of_speech, f.pronunciation, f.audio_asset_id, f.meaning, f.example, f.image_asset_id";
    private static final String VISIBLE = " AND status = 'PUBLISHED' AND EXISTS (SELECT 1 FROM flashcards c WHERE c.set_id = flashcard_sets.id)";

    private static final String COMPLETE = """
            UPDATE flashcard_set_progress p SET completed_at = current_timestamp
            WHERE p.set_id = ? AND p.completed_at IS NULL
              AND NOT EXISTS (
                SELECT 1 FROM flashcards c WHERE c.set_id = p.set_id
                AND NOT EXISTS (SELECT 1 FROM flashcard_progress f
                    WHERE f.set_id = c.set_id AND f.card_id = c.id AND f.user_id = p.user_id AND f.flipped)
              )
            """;

    private final JdbcTemplate jdbc;
    private final NamedParameterJdbcTemplate named;

    FlashcardRepository(JdbcTemplate jdbc, NamedParameterJdbcTemplate named) {
        this.jdbc = jdbc;
        this.named = named;
    }

    public List<Summary> byTopics(Collection<Long> topicIds, boolean publishedOnly) {
        if (topicIds.isEmpty()) {
            return List.of();
        }
        return named.query("SELECT " + SET_COLUMNS + " FROM flashcard_sets WHERE topic_id IN (:topics)"
                        + (publishedOnly ? VISIBLE : "") + " ORDER BY sort_order, id",
                Map.of("topics", topicIds), (rs, row) -> summary(rs));
    }

    public Optional<Summary> find(long id) {
        return find(id, "");
    }

    public Optional<Summary> lockForEdit(long id) {
        return find(id, " FOR UPDATE");
    }

    public Optional<Summary> findPublished(long id, boolean recordProgress) {
        return find(id, VISIBLE + (recordProgress ? " FOR SHARE" : ""));
    }

    private Optional<Summary> find(long id, String suffix) {
        return jdbc.query("SELECT " + SET_COLUMNS + " FROM flashcard_sets WHERE id = ?" + suffix,
                (rs, row) -> summary(rs), id).stream().findFirst();
    }

    private static Summary summary(ResultSet rs) throws SQLException {
        return new Summary(rs.getLong("id"), rs.getLong("topic_id"), rs.getObject("section_id", Long.class),
                rs.getInt("sort_order"), rs.getString("title"), rs.getString("status"), rs.getBoolean("practice_enabled"));
    }

    public List<Card> cards(long setId) {
        return jdbc.query("SELECT " + CARD_COLUMNS + " FROM flashcards f WHERE f.set_id = ? ORDER BY f.sort_order, f.id",
                (rs, row) -> card(rs), setId);
    }

    /** Thẻ của các bộ đã xuất bản khác cùng Topic, làm đáp án nhiễu cho bài luyện (FR-LMS-08). */
    public List<Card> neighbourCards(long topicId, long setId, int limit) {
        return jdbc.query("SELECT " + CARD_COLUMNS + """
                 FROM flashcards f JOIN flashcard_sets s ON s.id = f.set_id
                WHERE s.topic_id = ? AND s.id <> ? AND s.status = 'PUBLISHED' ORDER BY s.sort_order, s.id, f.sort_order, f.id LIMIT ?
                """, (rs, row) -> card(rs), topicId, setId, limit);
    }

    private static Card card(ResultSet rs) throws SQLException {
        return new Card(rs.getLong("id"), rs.getString("word"), rs.getString("part_of_speech"), rs.getString("pronunciation"),
                rs.getObject("audio_asset_id", Long.class), rs.getString("meaning"), rs.getString("example"),
                rs.getObject("image_asset_id", Long.class), null, null);
    }

    /** true = lần đầu người này luyện xong bộ. Câu UPDATE có điều kiện nên hai phiên đua nhau chỉ một bên nhận true. */
    public boolean markPracticed(long setId, long userId) {
        return jdbc.update("""
                UPDATE flashcard_set_progress SET practiced_at = current_timestamp
                WHERE set_id = ? AND user_id = ? AND practiced_at IS NULL
                """, setId, userId) == 1;
    }

    public long create(long topicId, long sectionId, int order, String title) {
        return jdbc.queryForObject("""
                INSERT INTO flashcard_sets (topic_id, section_id, sort_order, title)
                VALUES (?, ?, ?, ?) RETURNING id
                """, Long.class, topicId, sectionId, order, title);
    }

    public void rename(long id, String title) {
        jdbc.update("UPDATE flashcard_sets SET title = ?, updated_at = current_timestamp WHERE id = ?", title, id);
    }

    public void setPublished(long id, boolean published) {
        jdbc.update("UPDATE flashcard_sets SET status = ?, updated_at = current_timestamp WHERE id = ?",
                published ? "PUBLISHED" : "DRAFT", id);
    }

    public void setPracticeEnabled(long id, boolean enabled) {
        jdbc.update("UPDATE flashcard_sets SET practice_enabled = ?, updated_at = current_timestamp WHERE id = ?", enabled, id);
    }

    public int nextCardOrder(long setId) {
        return jdbc.queryForObject("SELECT coalesce(max(sort_order), -1) + 1 FROM flashcards WHERE set_id = ?", Integer.class, setId);
    }

    public void insertCard(long setId, CardInput input, int order) {
        jdbc.update("""
                INSERT INTO flashcards (word, part_of_speech, pronunciation, audio_asset_id, meaning, example, image_asset_id, set_id, sort_order)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, input.word(), input.partOfSpeech(), input.pronunciation(), input.audioAssetId(), input.meaning(),
                input.example(), input.imageAssetId(), setId, order);
    }

    public int updateCard(long setId, long cardId, CardInput input) {
        return jdbc.update("""
                UPDATE flashcards SET word = ?, part_of_speech = ?, pronunciation = ?, audio_asset_id = ?,
                    meaning = ?, example = ?, image_asset_id = ? WHERE set_id = ? AND id = ?
                """, input.word(), input.partOfSpeech(), input.pronunciation(), input.audioAssetId(), input.meaning(),
                input.example(), input.imageAssetId(), setId, cardId);
    }

    public void deleteCard(long setId, long cardId) {
        jdbc.update("DELETE FROM flashcards WHERE set_id = ? AND id = ?", setId, cardId);
    }

    public void reorder(long setId, List<Long> ids) {
        List<Object[]> rows = new ArrayList<>();
        for (int i = 0; i < ids.size(); i++) {
            rows.add(new Object[] {i, setId, ids.get(i)});
        }
        jdbc.batchUpdate("UPDATE flashcards SET sort_order = ? WHERE set_id = ? AND id = ?", rows);
    }

    public List<CardInput> glossary(long topicId, long lessonId, List<Long> ids) {
        return named.query("""
                SELECT g.phrase, g.part_of_speech, g.meaning_vi, g.example, g.phones
                FROM lesson_glossary g JOIN lessons l ON l.id = g.lesson_id
                WHERE l.topic_id = :topic AND l.id = :lesson AND g.id IN (:ids)
                ORDER BY g.id
                """, Map.of("topic", topicId, "lesson", lessonId, "ids", ids),
                (rs, row) -> new CardInput(rs.getString("phrase"), rs.getString("part_of_speech"), rs.getString("phones"),
                        null, rs.getString("meaning_vi"), rs.getString("example"), null));
    }

    public Optional<Place> place(Summary set) {
        return jdbc.query("""
                SELECT lv.course_id, lv.id, t.is_free_trial
                FROM topics t JOIN course_levels lv ON lv.id = t.level_id JOIN courses c ON c.id = lv.course_id
                WHERE t.id = ? AND t.status = 'PUBLISHED' AND lv.status = 'PUBLISHED' AND c.status = 'PUBLISHED'
                """, (rs, row) -> new Place(set, rs.getLong(1), rs.getLong(2), rs.getBoolean(3)), set.topicId()).stream().findFirst();
    }

    public Map<Long, Integer> cardCounts(Collection<Long> setIds) {
        Map<Long, Integer> out = new HashMap<>();
        if (!setIds.isEmpty()) {
            named.query("SELECT set_id, count(*) FROM flashcards WHERE set_id IN (:ids) GROUP BY set_id", Map.of("ids", setIds),
                    (RowCallbackHandler) rs -> out.put(rs.getLong(1), rs.getInt(2)));
        }
        return out;
    }

    public Set<Long> completedSetIds(long userId, Collection<Long> setIds) {
        if (setIds.isEmpty()) {
            return Set.of();
        }
        return new HashSet<>(named.queryForList("""
                SELECT set_id FROM flashcard_set_progress WHERE user_id = :user AND set_id IN (:ids) AND completed_at IS NOT NULL
                """, Map.of("user", userId, "ids", setIds), Long.class));
    }

    /** Hoàn thành cho mọi người học đã lật hết thẻ hiện có (sau khi người soạn xóa thẻ hoặc xuất bản lại). */
    public void completeEligible(long setId) {
        jdbc.update(COMPLETE, setId);
    }

    public Progress progress(long setId, long userId) {
        return jdbc.query("""
                SELECT p.completed_at, c.card_id, c.flipped, c.remembered
                FROM flashcard_set_progress p LEFT JOIN flashcard_progress c ON c.set_id = p.set_id AND c.user_id = p.user_id
                WHERE p.set_id = ? AND p.user_id = ? ORDER BY c.card_id
                """, rs -> {
                    if (!rs.next()) {
                        return new Progress(List.of(), List.of(), null);
                    }
                    var completed = rs.getObject("completed_at", OffsetDateTime.class);
                    List<Long> flipped = new ArrayList<>();
                    List<Long> remembered = new ArrayList<>();
                    do {
                        if (rs.getBoolean("flipped")) {
                            flipped.add(rs.getLong("card_id"));
                        }
                        if (rs.getBoolean("remembered")) {
                            remembered.add(rs.getLong("card_id"));
                        }
                    } while (rs.next());
                    return new Progress(flipped, remembered, completed == null ? null : completed.toInstant());
                }, setId, userId);
    }

    public boolean containsCard(long setId, long cardId) {
        return Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM flashcards WHERE set_id = ? AND id = ?)", Boolean.class, setId, cardId));
    }

    public void record(long setId, long userId, long cardId, boolean flipped, Boolean remembered) {
        // Upsert locks the learner's set progress until the completion check ends.
        jdbc.update("""
                INSERT INTO flashcard_set_progress (set_id, user_id) VALUES (?, ?)
                ON CONFLICT (set_id, user_id) DO UPDATE SET user_id = excluded.user_id
                """, setId, userId);
        jdbc.update("""
                INSERT INTO flashcard_progress (set_id, user_id, card_id, flipped, remembered)
                VALUES (?, ?, ?, ?, coalesce(?::boolean, false))
                ON CONFLICT (set_id, user_id, card_id) DO UPDATE
                SET flipped = flashcard_progress.flipped OR excluded.flipped,
                    remembered = coalesce(?::boolean, flashcard_progress.remembered)
                """, setId, userId, cardId, flipped, remembered, remembered);
        jdbc.update(COMPLETE + " AND p.user_id = ?", setId, userId);
    }
}
