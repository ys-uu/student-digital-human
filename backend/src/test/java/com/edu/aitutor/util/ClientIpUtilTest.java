package com.edu.aitutor.util;

import com.edu.aitutor.framework.web.ClientIpUtil;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ClientIpUtilTest {

    @Test
    void prefersRealIpSetByNginx() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("172.17.0.1");
        request.addHeader("X-Real-IP", "203.0.113.9");
        request.addHeader("X-Forwarded-For", "198.51.100.2, 203.0.113.9");

        assertEquals("203.0.113.9", ClientIpUtil.resolve(request));
    }

    @Test
    void fallsBackToFirstValidForwardedFor() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("172.17.0.1");
        request.addHeader("X-Forwarded-For", "unknown, 198.51.100.7, 10.0.0.1");

        assertEquals("198.51.100.7", ClientIpUtil.resolve(request));
    }

    @Test
    void fallsBackToRemoteAddr() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("192.168.1.20");

        assertEquals("192.168.1.20", ClientIpUtil.resolve(request));
    }

    @Test
    void ignoresSpoofedHeadersFromPublicClient() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("203.0.113.50");
        request.addHeader("X-Real-IP", "10.0.0.1");
        request.addHeader("X-Forwarded-For", "10.0.0.2");

        assertEquals("203.0.113.50", ClientIpUtil.resolve(request));
    }

    @Test
    void returnsUnknownWhenNothingIsValid() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("not-an-ip");

        assertEquals("unknown", ClientIpUtil.resolve(request));
    }

    @Test
    void normalizesIpv6LoopbackToIpv4() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("0:0:0:0:0:0:0:1");

        assertEquals("127.0.0.1", ClientIpUtil.resolve(request));
    }

    @Test
    void normalizesCompressedIpv6Loopback() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("::1");

        assertEquals("127.0.0.1", ClientIpUtil.resolve(request));
    }

    @Test
    void unwrapsIpv4MappedIpv6() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("172.17.0.1");
        request.addHeader("X-Real-IP", "::ffff:192.168.1.5");

        assertEquals("192.168.1.5", ClientIpUtil.resolve(request));
    }
}