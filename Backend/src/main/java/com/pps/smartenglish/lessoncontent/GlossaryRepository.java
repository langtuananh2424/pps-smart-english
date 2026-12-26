package com.pps.smartenglish.lessoncontent;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface GlossaryRepository extends JpaRepository<GlossaryEntry, Long> {

    List<GlossaryEntry> findByLessonIdOrderByIdAsc(Long lessonId);

    long countByLessonId(Long lessonId);

    boolean existsByLessonIdAndPhraseKey(Long lessonId, String phraseKey);

    boolean existsByLessonIdAndPhraseKeyAndIdNot(Long lessonId, String phraseKey, Long id);

    /** Số lượt học viên đã luyện phát âm mục này (FR-AI-05); có thì không xóa để lịch sử học viên không mất. */
    @Query(nativeQuery = true, value = "select count(*) from word_pronunciation_attempts where glossary_id = :id")
    long countPronunciationAttempts(@Param("id") long id);
}
