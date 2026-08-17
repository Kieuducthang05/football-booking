package com.footballbooking.stadium.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record UpsertStadiumRequest(
		@NotBlank @Size(max = 150) String name,
		@Size(max = 2000) String description,
		@NotBlank @Size(max = 255) String address,
		@Size(max = 100) String ward,
		@Size(max = 100) String district,
		@NotBlank @Size(max = 100) String city,
		@NotBlank @Size(max = 30) String phone) {
}
