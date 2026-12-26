package com.pps.smartenglish.shared.web;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

class ClientIpTest {

    private static String of(String header) {
        var req = new MockHttpServletRequest();
        req.addHeader("X-Real-IP", header);
        return ClientIp.of(req);
    }

    @Test
    void ipv6CollapsesToSlash64() {
        assertEquals("2001:db8:1:2:0:0:0:0/64", of("2001:db8:1:2:aaaa:bbbb:cccc:dddd"));
        assertEquals(of("2001:db8:1:2::1"), of("2001:0db8:0001:0002:ffff::9"));
    }

    @Test
    void mappedIpv4AndPlainValuesAreKept() {
        assertEquals("203.0.113.7", of("::ffff:203.0.113.7"));
        assertEquals("203.0.113.7", of("203.0.113.7"));
        assertEquals("not:an:address", of("not:an:address"));
    }
}
