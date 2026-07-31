package com.footballbooking.pricing.application;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import com.footballbooking.common.exception.BusinessException;
import com.footballbooking.pricing.api.GenerateSlotPreviewRequest;
import com.footballbooking.pricing.api.GeneratedSlotResponse;
import com.footballbooking.pricing.api.SlotPlanPreviewResponse;

@Service
public class FieldSlotGenerationService {

	private static final int MAXIMUM_GENERATED_SLOTS = 100;

	public SlotPlanPreviewResponse generate(GenerateSlotPreviewRequest request) {
		validateDuration(request.durationMinutes());
		validateBreak(request.breakMinutes());
		validateWindow(request.windowStartTime(), request.windowEndTime());
		validatePrice(request.defaultPrice());

		long windowMinutes = Duration.between(
				request.windowStartTime(),
				request.windowEndTime()).toMinutes();
		if (windowMinutes < request.durationMinutes()) {
			throw invalid(
					"INVALID_SLOT_WINDOW",
					"The slot window must fit at least one complete slot");
		}

		List<GeneratedSlotResponse> slots = new ArrayList<>();
		LocalTime cursor = request.windowStartTime();
		while (true) {
			LocalTime slotEnd = cursor.plusMinutes(request.durationMinutes());
			if (!slotEnd.isAfter(cursor) || slotEnd.isAfter(request.windowEndTime())) {
				break;
			}
			if (slots.size() >= MAXIMUM_GENERATED_SLOTS) {
				throw invalid(
						"INVALID_SLOT_WINDOW",
						"The requested window would generate more than 100 slots");
			}
			slots.add(new GeneratedSlotResponse(
					cursor,
					slotEnd,
					request.durationMinutes(),
					request.defaultPrice(),
					true,
					slots.size()));
			cursor = slotEnd.plusMinutes(request.breakMinutes());
			if (!cursor.isAfter(slotEnd) && request.breakMinutes() > 0) {
				break;
			}
		}

		int remainingMinutes = cursor.isBefore(request.windowEndTime())
				? Math.toIntExact(Duration.between(cursor, request.windowEndTime()).toMinutes())
				: 0;
		List<String> warnings = remainingMinutes > 0
				? List.of("Còn %d phút cuối ngày, không đủ để tạo một ca hoàn chỉnh."
						.formatted(remainingMinutes))
				: List.of();
		return new SlotPlanPreviewResponse(List.copyOf(slots), remainingMinutes, warnings);
	}

	public void validateDuration(int durationMinutes) {
		if (durationMinutes < 30 || durationMinutes > 240 || durationMinutes % 15 != 0) {
			throw invalid(
					"INVALID_SLOT_DURATION",
					"Slot duration must be from 30 to 240 minutes in 15-minute steps");
		}
	}

	public void validateBreak(int breakMinutes) {
		if (breakMinutes < 0 || breakMinutes > 60 || breakMinutes % 5 != 0) {
			throw invalid(
					"INVALID_SLOT_BREAK",
					"Slot break must be from 0 to 60 minutes in 5-minute steps");
		}
	}

	public void validateWindow(LocalTime startTime, LocalTime endTime) {
		if (startTime == null || endTime == null || !startTime.isBefore(endTime)) {
			throw invalid(
					"INVALID_SLOT_WINDOW",
					"Slot window start time must be before end time");
		}
	}

	public void validatePrice(BigDecimal price) {
		if (price == null || price.signum() <= 0) {
			throw invalid("INVALID_SLOT_PRICE", "Fixed slot price must be greater than zero");
		}
	}

	private BusinessException invalid(String code, String message) {
		return new BusinessException(code, message, HttpStatus.BAD_REQUEST);
	}
}
