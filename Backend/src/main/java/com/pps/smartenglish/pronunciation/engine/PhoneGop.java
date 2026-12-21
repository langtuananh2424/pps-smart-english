package com.pps.smartenglish.pronunciation.engine;

import java.util.List;

/**
 * Số liệu thô engine trả cho một từ (D-242): GOP từng âm theo thứ tự chuỗi âm đích, âm nghe rõ nhất khi khác âm đích, độ lệch giữa
 * đường tự do và đường ép buộc. noSignal: không có tiếng; tooShort: đoạn có tiếng quá ngắn so với số âm hoặc mô hình không nghe ra âm nào.
 */
public record PhoneGop(List<Phone> phones, double deviation, boolean noSignal, boolean tooShort, long engineMillis) {

    public record Phone(String phone, double gop, String heard) {}

    public static PhoneGop silent(long engineMillis) {
        return new PhoneGop(List.of(), 0, true, false, engineMillis);
    }

    public static PhoneGop tooShort(long engineMillis) {
        return new PhoneGop(List.of(), 0, false, true, engineMillis);
    }
}
