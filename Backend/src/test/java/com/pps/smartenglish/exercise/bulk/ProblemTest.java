package com.pps.smartenglish.exercise.bulk;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.pps.smartenglish.shared.error.ApiException;
import com.pps.smartenglish.shared.error.ErrorMessages;
import java.util.Locale;
import org.junit.jupiter.api.Test;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.http.HttpStatus;

/** ApiException.invalid() để lỗi trong getFields(): dòng nhập phải giữ đúng cột và hiện câu đã dịch, không hiện mã. */
class ProblemTest {

    private static ErrorMessages messages() {
        var source = new ResourceBundleMessageSource();
        source.setBasename("i18n/errors/exercise_content");
        source.setDefaultEncoding("UTF-8");
        source.setFallbackToSystemLocale(false);
        source.setAlwaysUseMessageFormat(true);
        return new ErrorMessages(source);
    }

    @Test
    void fieldErrorsKeepTheirColumnAndAreTranslated() {
        var problems = Problem.of(ApiException.invalid("type", "question_type_unsupported", "X"), "question");
        assertEquals(1, problems.size());
        LocaleContextHolder.setLocale(Locale.ENGLISH);
        try {
            var row = problems.get(0).view(messages());
            assertEquals("type", row.field());
            assertEquals("question_type_unsupported", row.code());
            assertTrue(row.message().contains("\"X\" is not supported"), row.message());
        } finally {
            LocaleContextHolder.resetLocaleContext();
        }
    }

    @Test
    void errorWithoutFieldGoesToTheFallbackColumn() {
        var error = ApiException.of(HttpStatus.BAD_REQUEST, "media_not_ready").message("listening_audio_not_ready", 5);
        var problem = Problem.of(error, "audio").get(0);
        assertEquals("audio", problem.field());
        assertEquals("listening_audio_not_ready", problem.msg().code());
    }
}
