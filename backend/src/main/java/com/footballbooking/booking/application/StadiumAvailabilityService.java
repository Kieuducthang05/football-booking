package com.footballbooking.booking.application;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.footballbooking.booking.api.AvailabilitySlotResponse;
import com.footballbooking.booking.api.AvailableFieldSlotResponse;
import com.footballbooking.booking.api.StadiumAvailabilitySlotResponse;
import com.footballbooking.common.exception.ResourceNotFoundException;
import com.footballbooking.field.domain.Field;
import com.footballbooking.field.domain.FieldStatus;
import com.footballbooking.field.infrastructure.FieldRepository;
import com.footballbooking.pricing.domain.SlotAvailabilityStatus;
import com.footballbooking.stadium.domain.StadiumStatus;
import com.footballbooking.stadium.infrastructure.StadiumRepository;

@Service
public class StadiumAvailabilityService {

	private final StadiumRepository stadiumRepository;
	private final FieldRepository fieldRepository;
	private final FieldAvailabilityService fieldAvailabilityService;

	public StadiumAvailabilityService(
			StadiumRepository stadiumRepository,
			FieldRepository fieldRepository,
			FieldAvailabilityService fieldAvailabilityService) {
		this.stadiumRepository = stadiumRepository;
		this.fieldRepository = fieldRepository;
		this.fieldAvailabilityService = fieldAvailabilityService;
	}

	@Transactional(readOnly = true)
	public List<StadiumAvailabilitySlotResponse> getAvailability(Long stadiumId, LocalDate date) {
		fieldAvailabilityService.validateDate(date);
		stadiumRepository.findByIdAndStatus(stadiumId, StadiumStatus.ACTIVE)
				.orElseThrow(() -> new ResourceNotFoundException("Stadium not found"));

		List<Field> fields = fieldRepository
				.findAllByStadiumIdAndStatusOrderByCreatedAtAsc(stadiumId, FieldStatus.ACTIVE);
		Map<ShiftKey, ShiftAvailability> shifts = new LinkedHashMap<>();
		for (Field field : fields) {
			for (AvailabilitySlotResponse slot : fieldAvailabilityService.getAvailability(field.getId(), date)) {
				ShiftKey key = new ShiftKey(
						slot.startTime(),
						slot.endTime(),
						slot.durationMinutes());
				ShiftAvailability shift = shifts.computeIfAbsent(
						key,
						ignored -> new ShiftAvailability(date, key));
				if (slot.status() == SlotAvailabilityStatus.AVAILABLE) {
					shift.add(field, slot);
				}
			}
		}

		return shifts.values().stream()
				.sorted(Comparator.comparing(ShiftAvailability::key))
				.map(ShiftAvailability::toResponse)
				.toList();
	}

	private record ShiftKey(
			LocalTime startTime,
			LocalTime endTime,
			int durationMinutes) implements Comparable<ShiftKey> {

		@Override
		public int compareTo(ShiftKey other) {
			int startComparison = startTime.compareTo(other.startTime);
			if (startComparison != 0) {
				return startComparison;
			}
			int endComparison = endTime.compareTo(other.endTime);
			return endComparison != 0
					? endComparison
					: Integer.compare(durationMinutes, other.durationMinutes);
		}
	}

	private static final class ShiftAvailability {

		private final LocalDate bookingDate;
		private final ShiftKey key;
		private final List<AvailableFieldSlotResponse> fields = new ArrayList<>();

		private ShiftAvailability(LocalDate bookingDate, ShiftKey key) {
			this.bookingDate = bookingDate;
			this.key = key;
		}

		private ShiftKey key() {
			return key;
		}

		private void add(Field field, AvailabilitySlotResponse slot) {
			fields.add(new AvailableFieldSlotResponse(
					field.getId(),
					field.getName(),
					field.getFieldType(),
					slot.slotTemplateId(),
					slot.priceAmount()));
		}

		private StadiumAvailabilitySlotResponse toResponse() {
			List<AvailableFieldSlotResponse> sortedFields = fields.stream()
					.sorted(Comparator.comparing(AvailableFieldSlotResponse::fieldName)
							.thenComparing(AvailableFieldSlotResponse::fieldId))
					.toList();
			BigDecimal minPrice = sortedFields.stream()
					.map(AvailableFieldSlotResponse::priceAmount)
					.min(BigDecimal::compareTo)
					.orElse(null);
			BigDecimal maxPrice = sortedFields.stream()
					.map(AvailableFieldSlotResponse::priceAmount)
					.max(BigDecimal::compareTo)
					.orElse(null);
			return new StadiumAvailabilitySlotResponse(
					bookingDate,
					key.startTime(),
					key.endTime(),
					key.durationMinutes(),
					minPrice,
					maxPrice,
					sortedFields);
		}
	}
}
