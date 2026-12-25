package com.pps.smartenglish.placement.service;

import com.pps.smartenglish.shared.error.ApiException;
import java.net.URI;
import java.net.URISyntaxException;

/** Link phòng Nói (16.4): https, có tên miền, không kèm thông tin đăng nhập; chặn javascript:, http:. */
final class RoomUrls {

    private static final int MAX = 500;

    private RoomUrls() {}

    /** Rỗng = không có link. */
    static String parse(String raw) {
        String url = raw == null ? "" : raw.strip();
        if (url.isEmpty()) {
            return null;
        }
        if (url.length() <= MAX) {
            try {
                var uri = new URI(url);
                if ("https".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null && uri.getHost().contains(".")
                        && uri.getRawUserInfo() == null) {
                    return url;
                }
            } catch (URISyntaxException e) {
                // rơi xuống lỗi chung bên dưới
            }
        }
        throw invalid();
    }

    static ApiException invalid() {
        return ApiException.invalid("roomUrl", "placement_room_url_invalid");
    }
}
