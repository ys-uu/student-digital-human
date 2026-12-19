package com.edu.aitutor.framework.security;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 内部接口令牌校验单测：缺失 / 错误 / 正确 / 未配置 / 非内部路径。
 */
class InternalTokenFilterTest {

    private InternalTokenFilter filterWithToken(String token) {
        InternalTokenFilter filter = new InternalTokenFilter();
        ReflectionTestUtils.setField(filter, "expectedToken", token);
        return filter;
    }

    @Test
    void rejectsMissingToken() throws Exception {
        InternalTokenFilter filter = filterWithToken("s3cr3t-token");
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/internal/kb/1/access");
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(request, response, chain);

        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(response.getContentAsString()).contains("1002");
        assertThat(chain.getRequest()).isNull();
    }

    @Test
    void rejectsWrongToken() throws Exception {
        InternalTokenFilter filter = filterWithToken("s3cr3t-token");
        MockHttpServletRequest request = new MockHttpServletRequest("PUT", "/internal/documents/1/ingest-callback");
        request.addHeader(InternalTokenFilter.HEADER, "wrong-token");
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(request, response, chain);

        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(chain.getRequest()).isNull();
    }

    @Test
    void rejectsWhenTokenNotConfigured() throws Exception {
        InternalTokenFilter filter = filterWithToken("");
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/internal/kb/1/access");
        request.addHeader(InternalTokenFilter.HEADER, "anything");
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(request, response, chain);

        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(chain.getRequest()).isNull();
    }

    @Test
    void passesWithCorrectTokenAndIgnoresExternalPaths() throws Exception {
        InternalTokenFilter filter = filterWithToken("s3cr3t-token");
        MockHttpServletRequest ok = new MockHttpServletRequest("GET", "/internal/kb/1/access");
        ok.addHeader(InternalTokenFilter.HEADER, "s3cr3t-token");
        MockFilterChain okChain = new MockFilterChain();
        filter.doFilter(ok, new MockHttpServletResponse(), okChain);
        assertThat(okChain.getRequest()).isNotNull();

        MockHttpServletRequest external = new MockHttpServletRequest("GET", "/api/v1/kb");
        MockFilterChain externalChain = new MockFilterChain();
        filter.doFilter(external, new MockHttpServletResponse(), externalChain);
        assertThat(externalChain.getRequest()).isNotNull();
    }
}
