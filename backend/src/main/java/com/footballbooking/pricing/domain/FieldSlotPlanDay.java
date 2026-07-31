package com.footballbooking.pricing.domain;

import java.time.DayOfWeek;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "field_slot_plan_days")
public class FieldSlotPlanDay {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "slot_plan_id", nullable = false)
	private FieldSlotPlan plan;

	@Enumerated(EnumType.STRING)
	@Column(name = "day_of_week", nullable = false, length = 9)
	private DayOfWeek dayOfWeek;

	protected FieldSlotPlanDay() {
	}

	private FieldSlotPlanDay(FieldSlotPlan plan, DayOfWeek dayOfWeek) {
		this.plan = plan;
		this.dayOfWeek = dayOfWeek;
	}

	static FieldSlotPlanDay create(FieldSlotPlan plan, DayOfWeek dayOfWeek) {
		return new FieldSlotPlanDay(plan, dayOfWeek);
	}

	public Long getId() {
		return id;
	}

	public FieldSlotPlan getPlan() {
		return plan;
	}

	public DayOfWeek getDayOfWeek() {
		return dayOfWeek;
	}
}
