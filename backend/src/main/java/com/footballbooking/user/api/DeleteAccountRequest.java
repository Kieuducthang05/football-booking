package com.footballbooking.user.api;

import jakarta.validation.constraints.Size;

public record DeleteAccountRequest(
		@Size(max = 128) String currentPassword,
		@Size(max = 8192) String googleCredential) {
	@Override
	public String toString() {
		return "DeleteAccountRequest[currentPassword=[REDACTED], googleCredential=[REDACTED]]";
	}
}
