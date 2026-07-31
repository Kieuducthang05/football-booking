package com.footballbooking.pricing.infrastructure;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.footballbooking.pricing.domain.FieldSlotOverride;

public interface FieldSlotOverrideRepository extends JpaRepository<FieldSlotOverride, Long> {

	List<FieldSlotOverride> findAllByFieldIdAndSpecificDateOrderByIdAsc(
			Long fieldId,
			LocalDate specificDate);

	List<FieldSlotOverride> findAllByFieldIdAndSpecificDateBetweenOrderBySpecificDateAscIdAsc(
			Long fieldId,
			LocalDate from,
			LocalDate to);

	@Query("""
			select override
			from FieldSlotOverride override
			where override.id = :overrideId
			  and override.field.id = :fieldId
			  and override.field.stadium.owner.id = :ownerId
			""")
	Optional<FieldSlotOverride> findOwnedById(
			@Param("overrideId") Long overrideId,
			@Param("fieldId") Long fieldId,
			@Param("ownerId") Long ownerId);
}
