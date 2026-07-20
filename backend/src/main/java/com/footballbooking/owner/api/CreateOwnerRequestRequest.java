package com.footballbooking.owner.api;

import java.util.List;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CreateOwnerRequestRequest(
		@NotBlank @Size(max = 150) String businessName,
		@NotBlank @Size(max = 30) String contactPhone,
		@NotNull @Size(min = 1, max = 10) List<@NotBlank @Size(max = 2048) String> verificationDocuments) {
}
