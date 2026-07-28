package com.footballbooking.common.pagination;

import java.nio.charset.StandardCharsets;
import java.time.DateTimeException;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import com.footballbooking.common.exception.BusinessException;

@Component
public class CursorCodec {

	private static final String VERSION = "v1";
	private static final int MAXIMUM_ENCODED_LENGTH = 256;

	public String encode(Instant createdAt, long id) {
		CreatedAtIdCursor cursor = new CreatedAtIdCursor(createdAt, id);
		String payload = String.join(
				":",
				VERSION,
				Long.toString(cursor.createdAt().getEpochSecond()),
				Integer.toString(cursor.createdAt().getNano()),
				Long.toString(cursor.id()));
		return Base64.getUrlEncoder()
				.withoutPadding()
				.encodeToString(payload.getBytes(StandardCharsets.UTF_8));
	}

	public CreatedAtIdCursor decode(String encodedCursor) {
		if (encodedCursor == null || encodedCursor.isBlank()
				|| encodedCursor.length() > MAXIMUM_ENCODED_LENGTH) {
			throw invalidCursor();
		}
		try {
			String payload = new String(
					Base64.getUrlDecoder().decode(encodedCursor),
					StandardCharsets.UTF_8);
			String[] values = payload.split(":", -1);
			if (values.length != 4 || !VERSION.equals(values[0])) {
				throw invalidCursor();
			}
			long epochSecond = Long.parseLong(values[1]);
			int nano = Integer.parseInt(values[2]);
			long id = Long.parseLong(values[3]);
			if (nano < 0 || nano > 999_999_999) {
				throw invalidCursor();
			}
			return new CreatedAtIdCursor(Instant.ofEpochSecond(epochSecond, nano), id);
		}
		catch (IllegalArgumentException | DateTimeException exception) {
			if (exception instanceof BusinessException businessException) {
				throw businessException;
			}
			throw invalidCursor();
		}
	}

	public Optional<CreatedAtIdCursor> decodeOptional(String encodedCursor) {
		return encodedCursor == null || encodedCursor.isBlank()
				? Optional.empty()
				: Optional.of(decode(encodedCursor));
	}

	private BusinessException invalidCursor() {
		return new BusinessException(
				"INVALID_CURSOR",
				"Cursor is missing or malformed",
				HttpStatus.BAD_REQUEST);
	}
}
