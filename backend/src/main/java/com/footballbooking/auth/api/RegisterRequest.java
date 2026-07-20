package com.footballbooking.auth.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
		@NotBlank @Size(max = 254) String email,
		@NotBlank @Size(min = 8, max = 72) String password,
		@NotBlank @Size(min = 2, max = 100) String fullName,
		@Size(max = 30) String phone) {

	@Override
	public String toString() {
		return "RegisterRequest[email=" + email + ", password=[REDACTED], fullName=" + fullName
				+ ", phone=" + phone + "]";
	}
}
