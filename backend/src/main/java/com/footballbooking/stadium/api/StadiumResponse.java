package com.footballbooking.stadium.api;

import java.math.BigDecimal;
import java.time.Instant;

import com.footballbooking.stadium.domain.Stadium;
import com.footballbooking.stadium.domain.StadiumStatus;

public record StadiumResponse(
		Long id,
		Long ownerId,
		String name,
		String description,
		String address,
		String ward,
		String district,
		String city,
		BigDecimal latitude,
		BigDecimal longitude,
		String phone,
		StadiumStatus status,
		Instant createdAt,
		Instant updatedAt) {

	public static StadiumResponse from(Stadium stadium) {
		return new StadiumResponse(
				stadium.getId(),
				stadium.getOwner().getId(),
				stadium.getName(),
				stadium.getDescription(),
				stadium.getAddress(),
				stadium.getWard(),
				stadium.getDistrict(),
				stadium.getCity(),
				stadium.getLatitude(),
				stadium.getLongitude(),
				stadium.getPhone(),
				stadium.getStatus(),
				stadium.getCreatedAt(),
				stadium.getUpdatedAt());
	}
}
