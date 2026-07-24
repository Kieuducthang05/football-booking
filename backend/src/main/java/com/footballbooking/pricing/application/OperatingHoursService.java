package com.footballbooking.pricing.application;

import java.time.DayOfWeek;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.footballbooking.common.exception.BusinessException;
import com.footballbooking.common.exception.ResourceNotFoundException;
import com.footballbooking.config.security.CurrentUserProvider;
import com.footballbooking.pricing.api.OperatingHoursItemRequest;
import com.footballbooking.pricing.api.OperatingHoursResponse;
import com.footballbooking.pricing.api.UpdateOperatingHoursRequest;
import com.footballbooking.pricing.domain.StadiumOperatingHours;
import com.footballbooking.pricing.infrastructure.StadiumOperatingHoursRepository;
import com.footballbooking.stadium.domain.Stadium;
import com.footballbooking.stadium.domain.StadiumStatus;
import com.footballbooking.stadium.infrastructure.StadiumRepository;

@Service
public class OperatingHoursService {

	private final StadiumOperatingHoursRepository operatingHoursRepository;
	private final StadiumRepository stadiumRepository;
	private final CurrentUserProvider currentUserProvider;

	public OperatingHoursService(
			StadiumOperatingHoursRepository operatingHoursRepository,
			StadiumRepository stadiumRepository,
			CurrentUserProvider currentUserProvider) {
		this.operatingHoursRepository = operatingHoursRepository;
		this.stadiumRepository = stadiumRepository;
		this.currentUserProvider = currentUserProvider;
	}

	@Transactional
	public List<OperatingHoursResponse> replace(Long stadiumId, UpdateOperatingHoursRequest request) {
		Stadium stadium = requireOwnedStadium(stadiumId);
		validate(request.hours());

		operatingHoursRepository.deleteAllByStadiumId(stadiumId);
		operatingHoursRepository.flush();
		List<StadiumOperatingHours> replacement = request.hours().stream()
				.map(item -> StadiumOperatingHours.create(
						stadium,
						item.dayOfWeek(),
						item.openTime(),
						item.closeTime(),
						item.closed()))
				.toList();
		return sort(operatingHoursRepository.saveAllAndFlush(replacement));
	}

	@Transactional(readOnly = true)
	public List<OperatingHoursResponse> getOwner(Long stadiumId) {
		requireOwnedStadium(stadiumId);
		return sort(operatingHoursRepository.findAllByStadiumIdOrderByDayOfWeek(stadiumId));
	}

	@Transactional(readOnly = true)
	public List<OperatingHoursResponse> getPublic(Long stadiumId) {
		stadiumRepository.findByIdAndStatus(stadiumId, StadiumStatus.ACTIVE)
				.orElseThrow(() -> new ResourceNotFoundException("Stadium not found"));
		return sort(operatingHoursRepository.findAllByStadiumIdOrderByDayOfWeek(stadiumId));
	}

	private Stadium requireOwnedStadium(Long stadiumId) {
		return stadiumRepository.findByIdAndOwnerId(stadiumId, currentUserProvider.requireUserId())
				.orElseThrow(() -> new ResourceNotFoundException("Stadium not found"));
	}

	private void validate(List<OperatingHoursItemRequest> hours) {
		Set<DayOfWeek> days = EnumSet.noneOf(DayOfWeek.class);
		for (OperatingHoursItemRequest item : hours) {
			if (!days.add(item.dayOfWeek())) {
				throw invalidHours("Each day of the week must appear exactly once");
			}
			if (item.closed()) {
				if (item.openTime() != null || item.closeTime() != null) {
					throw invalidHours("Closed days must not define opening or closing times");
				}
			}
			else if (item.openTime() == null || item.closeTime() == null
					|| !item.openTime().isBefore(item.closeTime())) {
				throw invalidHours("Open time must be before close time for open days");
			}
		}
		if (!days.equals(EnumSet.allOf(DayOfWeek.class))) {
			throw invalidHours("The schedule must contain all seven days of the week");
		}
	}

	private List<OperatingHoursResponse> sort(List<StadiumOperatingHours> hours) {
		return hours.stream()
				.sorted(Comparator.comparingInt(item -> item.getDayOfWeek().getValue()))
				.map(OperatingHoursResponse::from)
				.toList();
	}

	private BusinessException invalidHours(String message) {
		return new BusinessException("INVALID_OPERATING_HOURS", message, HttpStatus.BAD_REQUEST);
	}
}
