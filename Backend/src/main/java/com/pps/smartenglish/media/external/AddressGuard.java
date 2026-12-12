package com.pps.smartenglish.media.external;

import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.UnknownHostException;

/**
 * PR 7d (D-204 Q1, chặn SSRF): địa chỉ máy chủ không được tự gọi tới khi tải link ngoài. Gồm loopback, mạng riêng, link-local (có
 * 169.254.169.254 của metadata đám mây), CGNAT, multicast, dải dành riêng/tài liệu, IPv6 ULA và IPv6 bọc IPv4 (mapped, NAT64, 6to4).
 */
public final class AddressGuard {

    private AddressGuard() {}

    public static boolean isBlocked(InetAddress a) {
        if (a.isAnyLocalAddress() || a.isLoopbackAddress() || a.isLinkLocalAddress() || a.isSiteLocalAddress() || a.isMulticastAddress()) {
            return true;
        }
        byte[] b = a.getAddress();
        if (a instanceof Inet4Address) {
            return blockedV4(b);
        }
        if (a instanceof Inet6Address) {
            return blockedV6(b);
        }
        return true;
    }

    private static boolean blockedV4(byte[] b) {
        int o0 = b[0] & 0xFF;
        int o1 = b[1] & 0xFF;
        int o2 = b[2] & 0xFF;
        return o0 == 0 // 0.0.0.0/8 "mạng này"
                || o0 == 127
                || o0 == 10
                || o0 == 100 && (o1 & 0xC0) == 64 // 100.64.0.0/10 CGNAT (cả 100.100.100.200 metadata Alibaba)
                || o0 == 169 && o1 == 254
                || o0 == 172 && (o1 & 0xF0) == 16
                || o0 == 192 && o1 == 168
                || o0 == 192 && o1 == 0 && (o2 == 0 || o2 == 2) // 192.0.0.0/24 IETF, 192.0.2.0/24 tài liệu
                || o0 == 198 && (o1 == 18 || o1 == 19) // 198.18.0.0/15 đo kiểm
                || o0 == 198 && o1 == 51 && o2 == 100
                || o0 == 203 && o1 == 0 && o2 == 113
                || o0 >= 224; // multicast, 240.0.0.0/4 dành riêng, 255.255.255.255
    }

    private static boolean blockedV6(byte[] b) {
        int b0 = b[0] & 0xFF;
        if ((b0 & 0xFE) == 0xFC || b0 == 0xFF) { // fc00::/7 ULA, ff00::/8 multicast
            return true;
        }
        if (b0 == 0xFE && (b[1] & 0xC0) == 0x80 || b0 == 0xFE && (b[1] & 0xC0) == 0xC0) { // fe80::/10, fec0::/10
            return true;
        }
        if (b0 == 0x20 && b[1] == 0x01 && (b[2] & 0xFF) == 0x0D && (b[3] & 0xFF) == 0xB8) { // 2001:db8::/32 tài liệu
            return true;
        }
        if (b0 == 0x20 && b[1] == 0x02) { // 2002::/16 6to4: IPv4 ở byte 2..5
            return blockedV4(new byte[] {b[2], b[3], b[4], b[5]});
        }
        boolean first10Zero = true;
        for (int i = 0; i < 10; i++) {
            first10Zero &= b[i] == 0;
        }
        boolean mapped = first10Zero && (b[10] & 0xFF) == 0xFF && (b[11] & 0xFF) == 0xFF; // ::ffff:a.b.c.d
        boolean compat = first10Zero && b[10] == 0 && b[11] == 0; // ::a.b.c.d (cả :: và ::1)
        boolean nat64 = b0 == 0x00 && (b[1] & 0xFF) == 0x64 && (b[2] & 0xFF) == 0xFF && (b[3] & 0xFF) == 0x9B; // 64:ff9b::/96
        if (mapped || compat || nat64) {
            return compat && isZeroOrOne(b) || blockedV4(new byte[] {b[12], b[13], b[14], b[15]});
        }
        return false;
    }

    private static boolean isZeroOrOne(byte[] b) {
        for (int i = 12; i < 15; i++) {
            if (b[i] != 0) {
                return false;
            }
        }
        return b[15] == 0 || b[15] == 1;
    }

    /** Địa chỉ một máy chủ ngoài bị từ chối; là UnknownHostException để đi xuyên qua thư viện HTTP như lỗi DNS. */
    public static final class BlockedAddressException extends UnknownHostException {
        public BlockedAddressException(String host) {
            super("Địa chỉ nội bộ hoặc dành riêng: " + host);
        }
    }
}
