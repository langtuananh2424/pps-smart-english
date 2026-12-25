package com.pps.smartenglish.placement.service;

import com.pps.smartenglish.shared.error.ApiException;
import java.text.Normalizer;
import java.util.regex.Pattern;

/** Họ tên, số điện thoại đã chuẩn hóa của người làm bài (D-262). */
record PlacementContact(String fullName, String phone) {

    private static final Pattern SPACES = Pattern.compile("(?U)\\s+");
    private static final Pattern FORBIDDEN = Pattern.compile("[\\p{Cc}\\p{Cf}\\p{Cs}]");

    /** Sai thì 400 validation_failed, báo cả hai ô cùng lúc. */
    static PlacementContact of(String rawName, String rawPhone) {
        String name = rawName == null ? "" : normalizeName(rawName);
        int length = name.codePointCount(0, name.length());
        boolean badName = length < 2 || length > 100 || FORBIDDEN.matcher(name).find();
        var phone = VnPhone.normalize(rawPhone);
        if (badName) {
            var error = ApiException.invalid("fullName", "placement_name_invalid");
            throw phone.isPresent() ? error : error.field("phone", "placement_phone_invalid");
        }
        return new PlacementContact(name, phone.orElseThrow(() -> ApiException.invalid("phone", "placement_phone_invalid")));
    }

    /** NFC để tên gõ kiểu tổ hợp và dựng sẵn tìm ra nhau. */
    static String normalizeName(String raw) {
        return SPACES.matcher(Normalizer.normalize(raw, Normalizer.Form.NFC)).replaceAll(" ").strip();
    }

    @Override
    public String toString() {
        return "PlacementContact[redacted]";
    }
}
