package com.footballbooking.chat.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record ChatContextRequest(
		@NotBlank @Size(max = 30) String type,
		@Positive Long id) {
}
