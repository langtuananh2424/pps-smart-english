package com.pps.smartenglish.shared.error;

import java.util.Arrays;
import java.util.Collection;
import java.util.Locale;
import java.util.stream.Collectors;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Component;

/** Dịch Msg theo ngôn ngữ của request (Accept-Language). Dùng cả cho lỗi trả trong body 200 (nhập file, lô học viên). */
@Component
public class ErrorMessages {

    private final MessageSource source;

    public ErrorMessages(MessageSource source) {
        this.source = source;
    }

    /** msg null trả null để gọi thẳng cho trường lỗi tùy chọn. */
    public String text(Msg msg) {
        return text(msg, LocaleContextHolder.getLocale());
    }

    public String text(Msg msg, Locale locale) {
        if (msg == null) {
            return null;
        }
        Object[] args = Arrays.stream(msg.args()).map(a -> arg(a, locale)).toArray();
        return source.getMessage(msg.code(), args, msg.code(), locale);
    }

    /** Câu cho người dùng của một ApiException; thay cho getMessage() (chỉ dành cho log). */
    public String text(ApiException e) {
        return text(e, LocaleContextHolder.getLocale());
    }

    String text(ApiException e, Locale locale) {
        return text(e.getMsg(), locale);
    }

    /** Truyền chuỗi vào MessageFormat để số không bị thêm dấu phân tách nghìn. */
    private String arg(Object a, Locale locale) {
        if (a instanceof Msg m) {
            return text(m, locale);
        }
        if (a instanceof Collection<?> c) {
            return c.stream().map(x -> arg(x, locale)).collect(Collectors.joining(", "));
        }
        return String.valueOf(a);
    }
}
