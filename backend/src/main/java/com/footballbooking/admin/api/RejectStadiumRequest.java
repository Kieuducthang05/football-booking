package com.footballbooking.admin.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RejectStadiumRequest(
		@NotBlank @Size(max = 1000) String reason) {
}
