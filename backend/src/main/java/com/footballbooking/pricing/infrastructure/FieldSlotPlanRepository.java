package com.footballbooking.pricing.infrastructure;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.footballbooking.pricing.domain.FieldSlotPlan;
import com.footballbooking.pricing.domain.FieldSlotPlanStatus;

import jakarta.persistence.LockModeType;

public interface FieldSlotPlanRepository extends JpaRepository<FieldSlotPlan, Long> {

	@Query("""
			select plan
			from FieldSlotPlan plan
			where plan.field.id = :fieldId
			  and plan.field.stadium.owner.id = :ownerId
			order by plan.createdAt desc, plan.id desc
			""")
	List<FieldSlotPlan> findAllOwnedByField(
			@Param("fieldId") Long fieldId,
			@Param("ownerId") Long ownerId);

	@Query("""
			select plan
			from FieldSlotPlan plan
			where plan.id = :planId
			  and plan.field.id = :fieldId
			  and plan.field.stadium.owner.id = :ownerId
			""")
	Optional<FieldSlotPlan> findOwnedById(
			@Param("planId") Long planId,
			@Param("fieldId") Long fieldId,
			@Param("ownerId") Long ownerId);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("""
			select plan
			from FieldSlotPlan plan
			where plan.id = :planId
			  and plan.field.id = :fieldId
			  and plan.field.stadium.owner.id = :ownerId
			""")
	Optional<FieldSlotPlan> findOwnedByIdForUpdate(
			@Param("planId") Long planId,
			@Param("fieldId") Long fieldId,
			@Param("ownerId") Long ownerId);

	@Query("""
			select distinct plan
			from FieldSlotPlan plan
			join plan.days day
			where plan.field.id = :fieldId
			  and plan.status = :status
			  and plan.effectiveFrom <= :date
			  and (plan.effectiveTo is null or plan.effectiveTo >= :date)
			  and day.dayOfWeek = :dayOfWeek
			order by plan.effectiveFrom desc, plan.id desc
			""")
	List<FieldSlotPlan> findApplicablePlans(
			@Param("fieldId") Long fieldId,
			@Param("date") LocalDate date,
			@Param("dayOfWeek") DayOfWeek dayOfWeek,
			@Param("status") FieldSlotPlanStatus status);

	@Query("""
			select distinct plan
			from FieldSlotPlan plan
			join plan.days day
			where plan.field.id = :fieldId
			  and plan.status = :status
			  and (:excludedPlanId is null or plan.id <> :excludedPlanId)
			  and (plan.effectiveTo is null or plan.effectiveTo >= :effectiveFrom)
			  and (:effectiveTo is null or plan.effectiveFrom <= :effectiveTo)
			  and day.dayOfWeek in :days
			""")
	List<FieldSlotPlan> findPotentialConflicts(
			@Param("fieldId") Long fieldId,
			@Param("excludedPlanId") Long excludedPlanId,
			@Param("effectiveFrom") LocalDate effectiveFrom,
			@Param("effectiveTo") LocalDate effectiveTo,
			@Param("days") List<DayOfWeek> days,
			@Param("status") FieldSlotPlanStatus status);

	boolean existsByFieldIdAndStatus(Long fieldId, FieldSlotPlanStatus status);

}
