package com.pps.smartenglish.shared.web;

import jakarta.servlet.http.HttpServletRequest;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Arrays;

public final class ClientIp {

    private ClientIp() {}

    /** nginx đặt X-Real-IP từ CF-Connecting-IP; không có thì lấy địa chỉ kết nối. */
    public static String of(HttpServletRequest req) {
        String ip = req.getHeader("X-Real-IP");
        return normalize(ip == null || ip.isBlank() ? req.getRemoteAddr() : ip.trim());
    }

    /** Một thuê bao IPv6 thường có cả dải /64, đổi địa chỉ trong dải là né được hạn mức nên gộp về /64. */
    static String normalize(String ip) {
        if (ip == null || ip.indexOf(':') < 0) {
            return ip;
        }
        try {
            // ngoặc vuông buộc hiểu là địa chỉ IPv6 viết thẳng, không tra DNS
            InetAddress address = InetAddress.getByName("[" + ip + "]");
            if (!(address instanceof Inet6Address)) {
                return address.getHostAddress(); // IPv4-mapped
            }
            byte[] prefix = Arrays.copyOf(Arrays.copyOf(address.getAddress(), 8), 16);
            return InetAddress.getByAddress(prefix).getHostAddress() + "/64";
        } catch (UnknownHostException e) {
            return ip;
        }
    }
}
