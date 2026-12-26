package com.pps.smartenglish.shared.error;

import java.util.Arrays;

/** Một câu lỗi chưa dịch: mã trong i18n/errors và tham số. Tham số có thể là Msg khác hoặc danh sách (nối bằng ", "). */
public record Msg(String code, Object... args) {

    public static Msg of(String code, Object... args) {
        return new Msg(code, args);
    }

    @Override
    public String toString() {
        return args.length == 0 ? code : code + Arrays.toString(args);
    }
}
