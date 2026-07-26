package com.footballbooking.auth.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record GoogleLoginRequest(
		@NotBlank @Size(max = 10000) String credential) {

	@Override
	public String toString() {
		return "GoogleLoginRequest[credential=[REDACTED]]";
	}
}
