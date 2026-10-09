package com.footballbooking.auth.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import org.junit.jupiter.api.Test;
import com.footballbooking.user.domain.User;

class PasswordResetCodeTests {
	private final Instant now = Instant.parse("2026-10-10T00:00:00Z");
	private final User user = User.createCustomer("user@example.test", null, "hash", "User");

	@Test
	void newCodeUsesCurrentVersionAndRemainsSingleUse() {
		user.changePassword("new-hash");
		var code = new PasswordResetCode(user, "code-hash", now.plusSeconds(600), 5);
		assertThat(code.canBeUsed(now)).isTrue();
		code.markUsed(now);
		assertThat(code.canBeUsed(now)).isFalse();
	}

	@Test
	void ordinaryProfileChangeDoesNotInvalidateCode() {
		var code = new PasswordResetCode(user, "code-hash", now.plusSeconds(600), 5);
		user.updateProfile("New Name", null, null);
		assertThat(code.canBeUsed(now)).isTrue();
	}

	@Test
	void expiryAndAttemptLimitStillApplyAtCurrentVersion() {
		var code = new PasswordResetCode(user, "code-hash", now.plusSeconds(600), 1);
		assertThat(code.canBeUsed(now.plusSeconds(600))).isFalse();
		code.recordFailedAttempt();
		assertThat(code.canBeUsed(now)).isFalse();
	}
}
