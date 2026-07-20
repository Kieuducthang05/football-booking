package com.footballbooking.stadium.application;

import java.math.BigDecimal;
import java.time.LocalDate;

import com.footballbooking.field.domain.FieldType;

public record PublicStadiumSearchCriteria(
		String keyword,
		String city,
		String district,
		FieldType fieldType,
		BigDecimal minPrice,
		BigDecimal maxPrice,
		LocalDate date,
		int page,
		int size,
		String sortProperty,
		boolean ascending) {
}
