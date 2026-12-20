package com.pps.smartenglish.pronunciation.engine;

/** Cổng chấm từng âm của speaking engine (D-242). Tách interface để test thay bằng bản giả và để đổi nơi chạy mô hình sau này. */
public interface PhoneGopClient {

    /**
     * wav: WAV 16-bit đã kiểm sơ bộ; phones: token IPA espeak cách nhau dấu cách, đã chuẩn hóa.
     *
     * @throws PhoneGopException khi engine chưa cấu hình, bận, lỗi hoặc quá thời gian
     */
    PhoneGop score(byte[] wav, String phones) throws PhoneGopException;
}
