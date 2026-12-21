package com.footballbooking.chat.websocket;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.http.server.ServletServerHttpResponse;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.server.support.OriginHandshakeInterceptor;
import com.footballbooking.chat.application.ChatProperties;

class ChatOriginValidationTests {
	private ChatProperties.WebSocket settings(List<String> origins) {
		return new ChatProperties.WebSocket(origins, Duration.ofSeconds(10), Duration.ofSeconds(10),
				16384, 524288, Duration.ofSeconds(10));
	}

	@ParameterizedTest
	@ValueSource(strings = {"*", " * ", "\t*\t", "\n*\n"})
	void wildcardIsRejectedEvenWhenPaddedAndMixedWithExplicitOrigins(String wildcard) {
		assertThatThrownBy(() -> settings(List.of("https://web.example.test", wildcard)))
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("origins must be explicit");
	}

	@ParameterizedTest
	@ValueSource(strings = {"", " ", "\t"})
	void blankOriginCannotBeMixedIntoTheAllowlist(String blank) {
		assertThatThrownBy(() -> settings(List.of("https://web.example.test", blank)))
				.isInstanceOf(IllegalStateException.class);
	}

	@Test
	void trimmedExplicitOriginIsAllowedAndUnlistedOriginIsDeniedAtHandshake() throws Exception {
		var properties = settings(List.of(" https://web.example.test "));
		assertThat(properties.allowedOrigins()).containsExactly("https://web.example.test");
		var interceptor = new OriginHandshakeInterceptor(properties.allowedOrigins());
		for (String origin : List.of("https://web.example.test", "https://unlisted.example.test")) {
			var request = new MockHttpServletRequest("GET", "/ws");
			request.setScheme("https");
			request.setServerName("api.example.test");
			request.setServerPort(443);
			request.addHeader("Origin", origin);
			var response = new MockHttpServletResponse();
			boolean allowed = interceptor.beforeHandshake(new ServletServerHttpRequest(request),
					new ServletServerHttpResponse(response), mock(WebSocketHandler.class), new HashMap<>());
			assertThat(allowed).isEqualTo(origin.equals("https://web.example.test"));
			if (!allowed) assertThat(response.getStatus()).isEqualTo(403);
		}
	}
}
