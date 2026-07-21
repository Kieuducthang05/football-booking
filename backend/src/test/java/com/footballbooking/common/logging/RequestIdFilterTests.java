package com.footballbooking.common.logging;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class RequestIdFilterTests {

	private final RequestIdFilter filter = new RequestIdFilter();

	@Test
	void preservesSafeRequestIdAndClearsMdcAfterRequest() throws Exception {
		MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/health");
		request.addHeader(RequestIdFilter.HEADER_NAME, "client-correlation-123");
		MockHttpServletResponse response = new MockHttpServletResponse();

		filter.doFilter(request, response, new MockFilterChain());

		assertThat(response.getHeader(RequestIdFilter.HEADER_NAME))
				.isEqualTo("client-correlation-123");
		assertThat(request.getAttribute(RequestIdFilter.REQUEST_ATTRIBUTE))
				.isEqualTo("client-correlation-123");
		assertThat(MDC.get("requestId")).isNull();
	}

	@Test
	void replacesUnsafeRequestIdWithUuid() throws Exception {
		MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/health");
		request.addHeader(RequestIdFilter.HEADER_NAME, "unsafe request id\r\nInjected: true");
		MockHttpServletResponse response = new MockHttpServletResponse();

		filter.doFilter(request, response, new MockFilterChain());

		assertThat(response.getHeader(RequestIdFilter.HEADER_NAME))
				.matches("^[0-9a-f]{8}-[0-9a-f]{4}-[1-5][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$");
	}
}
