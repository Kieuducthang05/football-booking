package com.footballbooking.common.pagination;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;

import org.junit.jupiter.api.Test;

import com.footballbooking.common.exception.BusinessException;

class CursorCodecTests {

	private final CursorCodec codec = new CursorCodec();

	@Test
	void roundTripsCreatedAtAndIdUsingAnOpaqueUrlSafeValue() {
		Instant createdAt = Instant.parse("2026-07-28T10:11:12.123456789Z");

		String encoded = codec.encode(createdAt, 42);
		CreatedAtIdCursor decoded = codec.decode(encoded);

		assertThat(encoded).doesNotContain(":", "=", "+", "/");
		assertThat(decoded).isEqualTo(new CreatedAtIdCursor(createdAt, 42));
	}

	@Test
	void rejectsMalformedUnsupportedAndInvalidValues() {
		assertInvalid(null);
		assertInvalid("");
		assertInvalid("not-base64!");
		assertInvalid("djI6MToxOjE");
		assertInvalid("djE6MTotMTox");
		assertInvalid("djE6MTowOjA");
	}

	private void assertInvalid(String value) {
		assertThatThrownBy(() -> codec.decode(value))
				.isInstanceOf(BusinessException.class)
				.extracting("code")
				.isEqualTo("INVALID_CURSOR");
	}
}
