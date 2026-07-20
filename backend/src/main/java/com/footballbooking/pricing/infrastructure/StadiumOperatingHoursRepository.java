package com.footballbooking.pricing.infrastructure;

import java.time.DayOfWeek;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.footballbooking.pricing.domain.StadiumOperatingHours;

public interface StadiumOperatingHoursRepository extends JpaRepository<StadiumOperatingHours, Long> {

	List<StadiumOperatingHours> findAllByStadiumIdOrderByDayOfWeek(Long stadiumId);

	Optional<StadiumOperatingHours> findByStadiumIdAndDayOfWeek(Long stadiumId, DayOfWeek dayOfWeek);

	void deleteAllByStadiumId(Long stadiumId);
}
