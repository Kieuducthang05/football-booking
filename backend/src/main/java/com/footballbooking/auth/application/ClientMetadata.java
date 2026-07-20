package com.footballbooking.auth.application;

public record ClientMetadata(String ipAddress, String userAgent) {

	public ClientMetadata {
		ipAddress = truncate(ipAddress, 45);
		userAgent = truncate(userAgent, 255);
	}

	private static String truncate(String value, int maximumLength) {
		if (value == null) {
			return null;
		}
		return value.length() <= maximumLength ? value : value.substring(0, maximumLength);
	}
}
