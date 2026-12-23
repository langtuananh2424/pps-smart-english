package com.pps.smartenglish.exercise.bulk;

import com.pps.smartenglish.shared.error.Msg;

/** Lỗi của một dòng nhập (thiếu cột, sai cú pháp ô); field là tên cột để người nhập biết sửa ở đâu. */
public class RowException extends RuntimeException {

    private final String field;
    private final Msg msg;

    public RowException(String field, String code, Object... args) {
        super(code);
        this.field = field;
        this.msg = Msg.of(code, args);
    }

    public Msg msg() {
        return msg;
    }

    public String field() {
        return field;
    }
}
