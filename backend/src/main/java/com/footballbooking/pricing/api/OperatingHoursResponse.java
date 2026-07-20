package com.footballbooking.pricing.api;

import java.time.DayOfWeek;
import java.time.LocalTime;

import com.footballbooking.pricing.domain.StadiumOperatingHours;

public record OperatingHoursResponse(
		Long stadiumId,
		DayOfWeek dayOfWeek,
		LocalTime openTime,
		LocalTime closeTime,
		boolean closed) {

	public static OperatingHoursResponse from(StadiumOperatingHours operatingHours) {
		return new OperatingHoursResponse(
				operatingHours.getStadium().getId(),
				operatingHours.getDayOfWeek(),
				operatingHours.getOpenTime(),
				operatingHours.getCloseTime(),
				operatingHours.isClosed());
	}
}
