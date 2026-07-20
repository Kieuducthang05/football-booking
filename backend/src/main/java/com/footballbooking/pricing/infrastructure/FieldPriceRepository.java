package com.footballbooking.pricing.infrastructure;

import java.time.DayOfWeek;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.footballbooking.pricing.domain.FieldPrice;
import com.footballbooking.pricing.domain.FieldPriceStatus;

public interface FieldPriceRepository extends JpaRepository<FieldPrice, Long> {

	List<FieldPrice> findAllByFieldIdOrderByDayOfWeekAscStartTimeAscEffectiveFromDesc(Long fieldId);

	List<FieldPrice> findAllByFieldIdAndDayOfWeekAndStatus(
			Long fieldId,
			DayOfWeek dayOfWeek,
			FieldPriceStatus status);

	List<FieldPrice> findAllByFieldIdInAndStatusOrderByFieldIdAscPricePerHourAsc(
			List<Long> fieldIds,
			FieldPriceStatus status);

	Optional<FieldPrice> findByIdAndFieldStadiumOwnerId(Long id, Long ownerId);
}
