package com.footballbooking.stadium.api;

import java.math.BigDecimal;

import com.footballbooking.stadium.domain.StadiumStatus;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CreateStadiumRequest(
		@NotBlank @Size(max = 150) String name,
		@Size(max = 2000) String description,
		@NotBlank @Size(max = 255) String address,
		@Size(max = 100) String ward,
		@NotBlank @Size(max = 100) String district,
		@NotBlank @Size(max = 100) String city,
		@NotNull @DecimalMin("-90") @DecimalMax("90") @Digits(integer = 2, fraction = 6) BigDecimal latitude,
		@NotNull @DecimalMin("-180") @DecimalMax("180") @Digits(integer = 3, fraction = 7) BigDecimal longitude,
		@NotBlank @Size(max = 30) String phone,
		StadiumStatus status) {
}
