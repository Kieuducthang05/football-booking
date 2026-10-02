package com.footballbooking.auth;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import com.footballbooking.auth.api.ForgotPasswordRequest;
import com.footballbooking.auth.api.LoginRequest;
import com.footballbooking.auth.api.RegisterRequest;
import com.footballbooking.auth.api.ResetPasswordRequest;

class AuthenticationRequestDiagnosticTests {

	@Test
	void diagnosticStringsDoNotExposeCredentialsOrPersonalData() {
		assertRedacted(
				new LoginRequest("user@example.com", "SecretPassword123").toString(),
				"user@example.com", "SecretPassword123");
		assertRedacted(
				new RegisterRequest(
						"new@example.com",
						"SecretPassword123",
						"Sensitive Name",
						"+84901234567").toString(),
				"new@example.com", "SecretPassword123", "Sensitive Name", "+84901234567");
		assertRedacted(
				new ForgotPasswordRequest("forgot@example.com").toString(),
				"forgot@example.com");
		assertRedacted(
				new ResetPasswordRequest(
						"reset@example.com",
						"123456",
						"NewSecretPassword123").toString(),
				"reset@example.com", "123456", "NewSecretPassword123");
	}

	private void assertRedacted(String diagnostic, String... sensitiveValues) {
		assertThat(diagnostic).contains("[REDACTED]");
		for (String value : sensitiveValues) {
			assertThat(diagnostic).doesNotContain(value);
		}
	}
}
