package com.footballbooking.pricing.infrastructure;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.footballbooking.pricing.domain.FieldSlotTemplate;

public interface FieldSlotTemplateRepository extends JpaRepository<FieldSlotTemplate, Long> {

	List<FieldSlotTemplate> findAllByPlanIdOrderByDisplayOrderAscStartTimeAsc(Long planId);

	@Query("""
			select template
			from FieldSlotTemplate template
			where template.id = :templateId
			  and template.plan.field.id = :fieldId
			""")
	Optional<FieldSlotTemplate> findByIdAndFieldId(
			@Param("templateId") Long templateId,
			@Param("fieldId") Long fieldId);

	@Query(value = """
			SELECT plan.field_id AS fieldId,
			       MIN(template.price_amount) AS minPrice,
			       MAX(template.price_amount) AS maxPrice
			FROM field_slot_templates template
			JOIN field_slot_plans plan ON plan.id = template.slot_plan_id
			WHERE plan.field_id IN (:fieldIds)
			  AND plan.status = 'PUBLISHED'
			  AND plan.effective_from <= :date
			  AND (plan.effective_to IS NULL OR plan.effective_to >= :date)
			  AND template.is_bookable = TRUE
			GROUP BY plan.field_id
			""", nativeQuery = true)
	List<FieldSlotPriceRangeProjection> findPublishedPriceRanges(
			@Param("fieldIds") List<Long> fieldIds,
			@Param("date") LocalDate date);
}
