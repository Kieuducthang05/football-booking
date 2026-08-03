package com.footballbooking.owner.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RejectStadiumApplicationRequest(
		@NotBlank @Size(max = 500) String rejectionReason) {
}
