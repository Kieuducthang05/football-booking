package com.footballbooking.config.security;

import java.io.IOException;
import java.util.Locale;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.jwt.JwtValidationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@Component
public class RestAuthenticationEntryPoint implements AuthenticationEntryPoint {

	private final SecurityErrorWriter errorWriter;

	public RestAuthenticationEntryPoint(SecurityErrorWriter errorWriter) {
		this.errorWriter = errorWriter;
	}

	@Override
	public void commence(
			HttpServletRequest request,
			HttpServletResponse response,
			AuthenticationException authException) throws IOException, ServletException {
		boolean expired = hasExpiredError(authException);
		errorWriter.write(
				request,
				response,
				HttpStatus.UNAUTHORIZED,
				expired ? "TOKEN_EXPIRED" : "INVALID_TOKEN",
				expired ? "Access token has expired" : "Authentication is required or the access token is invalid");
	}

	private boolean hasExpiredError(Throwable throwable) {
		Throwable current = throwable;
		while (current != null) {
			if (current instanceof JwtValidationException validationException
					&& validationException.getErrors().stream().anyMatch(error ->
							error.getDescription() != null
									&& error.getDescription().toLowerCase(Locale.ROOT).contains("expired"))) {
				return true;
			}
			current = current.getCause();
		}
		return false;
	}
}
