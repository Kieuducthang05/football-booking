package com.footballbooking.config;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class AdminAccountPropertiesTests {

	@Test
	void allowsEmptyCredentialsWhenBootstrapIsDisabled() {
		assertThatCode(() -> new AdminAccountProperties(false, "", ""))
				.doesNotThrowAnyException();
	}

	@Test
	void acceptsValidCredentialsWhenBootstrapIsEnabled() {
		assertThatCode(() -> new AdminAccountProperties(
				true,
				"bootstrap-admin@example.com",
				"BootstrapPassphrase2026!"))
				.doesNotThrowAnyException();
	}

	@Test
	void rejectsMissingEmailWhenBootstrapIsEnabled() {
		assertThatThrownBy(() -> new AdminAccountProperties(
				true,
				" ",
				"BootstrapPassphrase2026!"))
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("ADMIN_EMAIL");
	}

	@Test
	void rejectsShortPasswordWhenBootstrapIsEnabled() {
		assertThatThrownBy(() -> new AdminAccountProperties(
				true,
				"bootstrap-admin@example.com",
				"too-short"))
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("at least 14 characters");
	}

	@Test
	void rejectsPasswordThatExceedsBcryptByteLimit() {
		String passwordLongerThan72Utf8Bytes = "ậ".repeat(25);

		assertThatThrownBy(() -> new AdminAccountProperties(
				true,
				"bootstrap-admin@example.com",
				passwordLongerThan72Utf8Bytes))
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("72 UTF-8 bytes");
	}
}
