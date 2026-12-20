package com.pps.smartenglish.lessoncontent;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;

public final class LessonContentDtos {

    private static final String NOT_BLANK = ".*\\S.*";
    private static final String SOURCE = "MANUAL|WIKTIONARY";

    private LessonContentDtos() {}

    /** lessonId chỉ để gom theo bài, không ra JSON. */
    public record SubtitleInfo(@JsonIgnore Long lessonId, String lang, int cueCount, Instant updatedAt) {}

    /**
     * phones: chuỗi âm ARPAbet không dấu nhấn (FR-AI-05, D-237); null = chưa có, web ẩn micro. stressedPhones: bản còn dấu nhấn để
     * hiển thị IPA (D-241); null = không biết dấu nhấn.
     */
    public record GlossaryItem(Long id, String phrase, String partOfSpeech, String meaningVi, String example, String source,
                               String phones, String stressedPhones) {}

    /**
     * Phía học viên. id để lưu lượt luyện phát âm (FR-AI-05); API lưu kiểm lại quyền xem bài nên lộ id không mở thêm gì.
     * phones null = không luyện phát âm được (ẩn micro). stressedPhones: để dựng phiên âm IPA (D-241).
     */
    public record GlossaryTerm(Long id, String phrase, String partOfSpeech, String meaningVi, String example, String source,
                               String phones, String stressedPhones) {}

    /** FR-AI-05: mục glossary mà module phát âm cần để kiểm quyền xem bài và biết có chuỗi âm hay không. Không ra JSON. */
    public record PronunciationTarget(long glossaryId, long lessonId, String phones) {}

    public record CreateGlossary(
            @NotBlank @Size(max = 100) String phrase,
            @Size(max = 30) String partOfSpeech,
            @NotBlank @Size(max = 500) String meaningVi,
            @Size(max = 500) String example,
            @NotBlank @Pattern(regexp = SOURCE, message = "MANUAL hoặc WIKTIONARY") String source,
            @Size(max = 400) String phones) {}

    /** phones: null = giữ (đổi phrase thì tự tra lại); chuỗi trống = tự tra lại từ CMUdict; có giá trị = Biên tập viên nhập. */
    public record PatchGlossary(
            @Size(max = 100) @Pattern(regexp = NOT_BLANK, message = "Không được để trống") String phrase,
            @Size(max = 30) String partOfSpeech,
            @Size(max = 500) @Pattern(regexp = NOT_BLANK, message = "Không được để trống") String meaningVi,
            @Size(max = 500) String example,
            @Pattern(regexp = SOURCE, message = "MANUAL hoặc WIKTIONARY") String source,
            @Size(max = 400) String phones) {}

    public record DictionarySuggestion(String word, String partOfSpeech, String meaningVi, String example) {}
}
