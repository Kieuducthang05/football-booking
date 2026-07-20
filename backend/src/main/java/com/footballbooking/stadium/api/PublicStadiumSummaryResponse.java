package com.footballbooking.stadium.api;

import java.math.BigDecimal;
import java.util.List;

import com.footballbooking.field.domain.FieldType;

public record PublicStadiumSummaryResponse(
		Long id,
		String name,
		String address,
		String ward,
		String district,
		String city,
		BigDecimal latitude,
		BigDecimal longitude,
		String phone,
		List<FieldType> fieldTypes,
		BigDecimal minPrice) {

	public PublicStadiumSummaryResponse {
		fieldTypes = List.copyOf(fieldTypes);
	}
}
