package com.footballbooking.pricing.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalTime;

import org.junit.jupiter.api.Test;

import com.footballbooking.common.exception.BusinessException;
import com.footballbooking.pricing.api.GenerateSlotPreviewRequest;

class FieldSlotGenerationServiceTests {

	private final FieldSlotGenerationService service = new FieldSlotGenerationService();

	@Test
	void generatesSixtyNinetyAndOneHundredTwentyMinuteSlots() {
		assertThat(generate(60, 0).slots()).hasSize(4)
				.last()
				.extracting(slot -> slot.startTime(), slot -> slot.endTime())
				.containsExactly(LocalTime.of(9, 0), LocalTime.of(10, 0));
		assertThat(generate(90, 0).slots()).hasSize(2)
				.last()
				.extracting(slot -> slot.startTime(), slot -> slot.endTime())
				.containsExactly(LocalTime.of(7, 30), LocalTime.of(9, 0));
		assertThat(generate(120, 0).slots()).hasSize(2);
	}

	@Test
	void appliesBreakAndReportsUnusedTail() {
		var preview = service.generate(new GenerateSlotPreviewRequest(
				LocalTime.of(6, 0),
				LocalTime.of(11, 0),
				90,
				15,
				new BigDecimal("350000")));

		assertThat(preview.slots()).hasSize(3);
		assertThat(preview.slots().get(1).startTime()).isEqualTo(LocalTime.of(7, 45));
		assertThat(preview.remainingMinutes()).isEqualTo(0);

		var tail = service.generate(new GenerateSlotPreviewRequest(
				LocalTime.of(6, 0),
				LocalTime.of(23, 0),
				90,
				0,
				new BigDecimal("350000")));
		assertThat(tail.slots()).hasSize(11);
		assertThat(tail.remainingMinutes()).isEqualTo(30);
		assertThat(tail.warnings()).singleElement().asString().contains("30 phút");
	}

	@Test
	void rejectsInvalidDurationBreakWindowAndPrice() {
		assertError(35, 0, new BigDecimal("1"), "INVALID_SLOT_DURATION");
		assertError(60, 7, new BigDecimal("1"), "INVALID_SLOT_BREAK");
		assertError(60, 0, BigDecimal.ZERO, "INVALID_SLOT_PRICE");

		assertThatThrownBy(() -> service.generate(new GenerateSlotPreviewRequest(
				LocalTime.of(10, 0),
				LocalTime.of(9, 0),
				60,
				0,
				BigDecimal.ONE)))
				.isInstanceOfSatisfying(
						BusinessException.class,
						exception -> assertThat(exception.getCode()).isEqualTo("INVALID_SLOT_WINDOW"));
	}

	private com.footballbooking.pricing.api.SlotPlanPreviewResponse generate(
			int durationMinutes,
			int breakMinutes) {
		return service.generate(new GenerateSlotPreviewRequest(
				LocalTime.of(6, 0),
				LocalTime.of(10, 0),
				durationMinutes,
				breakMinutes,
				new BigDecimal("350000")));
	}

	private void assertError(
			int durationMinutes,
			int breakMinutes,
			BigDecimal price,
			String code) {
		assertThatThrownBy(() -> service.generate(new GenerateSlotPreviewRequest(
				LocalTime.of(6, 0),
				LocalTime.of(10, 0),
				durationMinutes,
				breakMinutes,
				price)))
				.isInstanceOfSatisfying(
						BusinessException.class,
						exception -> assertThat(exception.getCode()).isEqualTo(code));
	}
}
