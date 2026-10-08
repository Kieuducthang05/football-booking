package com.footballbooking.chat.websocket;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties("app.chat.websocket.security")
public record ChatTransportSecurityProperties(
		@DefaultValue("2000") int maxSessions,
		@DefaultValue("5") int maxSessionsPerUser,
		@DefaultValue("120") int maxFrames,
		@DefaultValue("10s") Duration frameWindow,
		@DefaultValue("10s") Duration authenticationTimeout,
		@DefaultValue("4") int maxSubscriptions) {

	public ChatTransportSecurityProperties {
		if (maxSessions < 1 || maxSessions > 100_000
				|| maxSessionsPerUser < 1 || maxSessionsPerUser > maxSessions
				|| maxFrames < 1 || maxFrames > 10_000
				|| maxSubscriptions < 1 || maxSubscriptions > 100
				|| !validDuration(frameWindow) || !validDuration(authenticationTimeout)) {
			throw new IllegalStateException("Chat transport security limits are invalid");
		}
	}

	private static boolean validDuration(Duration duration) {
		return duration != null && duration.compareTo(Duration.ofSeconds(1)) >= 0
				&& duration.compareTo(Duration.ofMinutes(1)) <= 0;
	}
}
