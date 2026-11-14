package com.footballbooking.config.security;

import jakarta.servlet.http.HttpServletRequest;

/** Matches application endpoints independently of the deployment context path. */
final class SecurityRequestPath {
	private SecurityRequestPath() {
	}

	static String withinApplication(HttpServletRequest request) {
		String uri = request.getRequestURI();
		String context = request.getContextPath();
		// Preserve encoding and path segments; do not trust forwarded headers here.
		return context.isEmpty() ? uri : uri.substring(context.length());
	}
}
