package com.footballbooking.auth.api;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record ResetPasswordRequest(
		@NotBlank @Size(max = 254) @Email String email,
		@NotBlank @Pattern(regexp = "^[0-9]{6}$") String code,
		@NotBlank @Size(min = 8, max = 72) String newPassword) {

	@Override
	public String toString() {
		return "ResetPasswordRequest[email=[REDACTED], code=[REDACTED], "
				+ "newPassword=[REDACTED]]";
	}
}
