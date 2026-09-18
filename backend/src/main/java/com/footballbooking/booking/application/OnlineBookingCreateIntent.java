package com.footballbooking.booking.application;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.util.HexFormat;
import java.util.Objects;

import com.footballbooking.booking.api.CreateBookingRequest;

/**
 * Canonical client-authored intent for DEC-011 duplicate-command comparison.
 * Server-derived price, status, time, policy and availability are deliberately
 * excluded.
 */
record OnlineBookingCreateIntent(
		Long fieldId,
		LocalDate bookingDate,
		Long slotTemplateId,
		String contactName,
		String contactPhone,
		String notes) {

	static OnlineBookingCreateIntent from(CreateBookingRequest request) {
		Objects.requireNonNull(request, "request");
		return new OnlineBookingCreateIntent(
				request.fieldId(),
				request.bookingDate(),
				request.slotTemplateId(),
				normalizeRequired(request.contactName()),
				request.contactPhone(),
				normalizeOptional(request.notes()));
	}

	String fingerprint() {
		try {
			MessageDigest digest = MessageDigest.getInstance("SHA-256");
			add(digest, String.valueOf(fieldId));
			add(digest, String.valueOf(bookingDate));
			add(digest, String.valueOf(slotTemplateId));
			add(digest, contactName);
			add(digest, contactPhone);
			add(digest, notes);
			return HexFormat.of().formatHex(digest.digest());
		}
		catch (NoSuchAlgorithmException exception) {
			throw new IllegalStateException("SHA-256 is unavailable", exception);
		}
	}

	private static void add(MessageDigest digest, String value) {
		byte[] bytes = value == null
				? new byte[0]
				: value.getBytes(StandardCharsets.UTF_8);
		digest.update(ByteBuffer.allocate(Integer.BYTES).putInt(bytes.length).array());
		digest.update(bytes);
	}

	private static String normalizeRequired(String value) {
		return value.trim().replaceAll("\\s+", " ");
	}

	private static String normalizeOptional(String value) {
		if (value == null || value.isBlank()) {
			return null;
		}
		return value.trim();
	}
}
