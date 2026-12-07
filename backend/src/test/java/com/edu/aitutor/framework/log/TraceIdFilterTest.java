package com.edu.aitutor.framework.log;

import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

/**
 * {@link TraceIdFilter} 单元测试：无头时生成、合法头沿用、非法头重新生成、响应头回写，
 * 以及执行结束后 MDC 清理。
 */
class TraceIdFilterTest {

    private final TraceIdFilter filter = new TraceIdFilter();

    @AfterEach
    void tearDown() {
        TraceContext.clear();
    }

    @Test
    void noHeader_generates16CharAndWritesResponseHeader() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        filter.doFilter(request, response, chain);

        String traceId = response.getHeader(TraceContext.HEADER);
        assertNotNull(traceId);
        assertEquals(16, traceId.length());
        assertTrue(traceId.matches("[0-9a-f]{16}"));
        verify(chain).doFilter(request, response);
        // 过滤器 finally 已清理，当前线程无残留
        assertNull(TraceContext.get());
    }

    @Test
    void validHeader_isReusedAndEchoed() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(TraceContext.HEADER, "client-supplied-id_1");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        filter.doFilter(request, response, chain);

        assertEquals("client-supplied-id_1", response.getHeader(TraceContext.HEADER));
    }

    @Test
    void invalidHeader_isRejectedAndRegenerated() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        // 含空格与感叹号，不满足合法字符规则，属于潜在日志注入内容
        request.addHeader(TraceContext.HEADER, "bad id with spaces!");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        filter.doFilter(request, response, chain);

        String traceId = response.getHeader(TraceContext.HEADER);
        assertNotNull(traceId);
        assertEquals(16, traceId.length());
        assertNotEquals("bad id with spaces!", traceId);
    }
}
