package com.example.help_bridge.common.logging;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.assertj.core.api.Assertions.assertThat;

class MdcFiltersTest {

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void requestIdIsAvailableDuringTheRequestAndRemovedAfterwards() throws Exception {
        new RequestIdMdcFilter().doFilter(new MockHttpServletRequest(), new MockHttpServletResponse(),
                (request, response) -> assertThat(MDC.get("traceId")).hasSize(8));

        assertThat(MDC.get("traceId")).isNull();
    }

    @Test
    void currentUserIsAvailableDuringTheRequestAndRemovedAfterwards() throws Exception {
        SecurityContextHolder.getContext().setAuthentication(
                new TestingAuthenticationToken("APPLICANT:a@b.test", "secret"));

        new UserMdcFilter().doFilter(new MockHttpServletRequest(), new MockHttpServletResponse(),
                (request, response) -> assertThat(MDC.get("user")).isEqualTo("APPLICANT:a@b.test"));

        assertThat(MDC.get("user")).isNull();
    }
}
