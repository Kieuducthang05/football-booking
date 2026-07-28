package com.footballbooking.stadium.api;

import java.math.BigDecimal;
import java.util.List;

import com.footballbooking.pricing.api.OperatingHoursResponse;

public record PublicStadiumDetailResponse(
		Long id,
		String name,
		PublicStadiumOwnerResponse owner,
		String description,
		String address,
		String ward,
		String district,
		String city,
		BigDecimal latitude,
		BigDecimal longitude,
		String phone,
		List<String> imageUrls,
		List<OperatingHoursResponse> operatingHours,
		List<PublicFieldResponse> fields,
		BigDecimal minPrice,
		BigDecimal maxPrice,
		BigDecimal averageRating,
		long reviewCount) {

	public PublicStadiumDetailResponse {
		imageUrls = List.copyOf(imageUrls);
		operatingHours = List.copyOf(operatingHours);
		fields = List.copyOf(fields);
	}
}
