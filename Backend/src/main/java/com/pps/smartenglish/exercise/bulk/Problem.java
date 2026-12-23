package com.pps.smartenglish.exercise.bulk;

import com.pps.smartenglish.exercise.dto.ImportDtos.RowError;
import com.pps.smartenglish.shared.error.ApiException;
import com.pps.smartenglish.shared.error.ErrorMessages;
import com.pps.smartenglish.shared.error.Msg;
import jakarta.validation.ConstraintViolation;
import java.util.ArrayList;
import java.util.List;

/** Lỗi của một trường trong gói, chưa dịch. text khác null khi validator đã dịch sẵn (tham số nằm trong annotation). */
record Problem(String field, Msg msg, String text) {

    Problem(String field, Msg msg) {
        this(field, msg, null);
    }

    static Problem of(String field, ConstraintViolation<?> v) {
        return new Problem(field, Msg.of(v.getMessageTemplate().replaceAll("[{}]", "")), v.getMessage());
    }

    /** Lỗi từng trường của một ApiException; lỗi không gắn trường thì gắn vào fallbackField. */
    static List<Problem> of(ApiException e, String fallbackField) {
        List<Problem> out = new ArrayList<>();
        e.getFields().forEach((field, m) -> out.add(new Problem(field, m)));
        if (out.isEmpty()) {
            out.add(new Problem(fallbackField, e.getMsg()));
        }
        return out;
    }

    RowError view(ErrorMessages messages) {
        return new RowError(field, text != null ? text : messages.text(msg), msg.code());
    }
}
