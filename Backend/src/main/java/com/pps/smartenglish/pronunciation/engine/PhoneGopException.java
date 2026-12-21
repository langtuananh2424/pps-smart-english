package com.pps.smartenglish.pronunciation.engine;

/** unknownPhone: engine báo có token không thuộc bộ token của mô hình; còn lại là engine không chấm được lúc này. */
public class PhoneGopException extends Exception {

    private final boolean unknownPhone;

    public PhoneGopException(String message, boolean unknownPhone, Throwable cause) {
        super(message, cause);
        this.unknownPhone = unknownPhone;
    }

    public boolean unknownPhone() {
        return unknownPhone;
    }
}
