package com.footballbooking.pricing.domain;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import com.footballbooking.field.domain.Field;

import jakarta.persistence.CascadeType;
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
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

@Entity
@Table(name = "field_slot_plans")
public class FieldSlotPlan {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "field_id", nullable = false)
	private Field field;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "source_plan_id")
	private FieldSlotPlan sourcePlan;

	@Column(nullable = false, length = 150)
	private String name;

	@Column(name = "duration_minutes", nullable = false)
	private int durationMinutes;

	@Column(name = "break_minutes", nullable = false)
	private int breakMinutes;

	@Column(name = "window_start_time", nullable = false)
	private LocalTime windowStartTime;

	@Column(name = "window_end_time", nullable = false)
	private LocalTime windowEndTime;

	@Column(name = "effective_from", nullable = false)
	private LocalDate effectiveFrom;

	@Column(name = "effective_to")
	private LocalDate effectiveTo;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private FieldSlotPlanStatus status;

	@OneToMany(mappedBy = "plan", cascade = CascadeType.ALL, orphanRemoval = true)
	private Set<FieldSlotPlanDay> days = new LinkedHashSet<>();

	@OneToMany(mappedBy = "plan", cascade = CascadeType.ALL, orphanRemoval = true)
	@OrderBy("displayOrder ASC, startTime ASC")
	private List<FieldSlotTemplate> templates = new ArrayList<>();

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	@Version
	@Column(nullable = false)
	private long version;

	protected FieldSlotPlan() {
	}

	private FieldSlotPlan(
			Field field,
			FieldSlotPlan sourcePlan,
			String name,
			int durationMinutes,
			int breakMinutes,
			LocalTime windowStartTime,
			LocalTime windowEndTime,
			LocalDate effectiveFrom,
			LocalDate effectiveTo) {
		this.field = field;
		this.sourcePlan = sourcePlan;
		this.status = FieldSlotPlanStatus.DRAFT;
		updateDraft(
				name,
				durationMinutes,
				breakMinutes,
				windowStartTime,
				windowEndTime,
				effectiveFrom,
				effectiveTo);
	}

	public static FieldSlotPlan createDraft(
			Field field,
			String name,
			int durationMinutes,
			int breakMinutes,
			LocalTime windowStartTime,
			LocalTime windowEndTime,
			LocalDate effectiveFrom,
			LocalDate effectiveTo) {
		return new FieldSlotPlan(
				field,
				null,
				name,
				durationMinutes,
				breakMinutes,
				windowStartTime,
				windowEndTime,
				effectiveFrom,
				effectiveTo);
	}

	public static FieldSlotPlan createVersion(
			Field field,
			FieldSlotPlan sourcePlan,
			String name,
			LocalDate effectiveFrom) {
		return new FieldSlotPlan(
				field,
				sourcePlan,
				name,
				sourcePlan.durationMinutes,
				sourcePlan.breakMinutes,
				sourcePlan.windowStartTime,
				sourcePlan.windowEndTime,
				effectiveFrom,
				null);
	}

	@PrePersist
	void prePersist() {
		Instant now = Instant.now();
		createdAt = now;
		updatedAt = now;
	}

	@PreUpdate
	void preUpdate() {
		updatedAt = Instant.now();
	}

	public void updateDraft(
			String name,
			int durationMinutes,
			int breakMinutes,
			LocalTime windowStartTime,
			LocalTime windowEndTime,
			LocalDate effectiveFrom,
			LocalDate effectiveTo) {
		requireDraft();
		this.name = name;
		this.durationMinutes = durationMinutes;
		this.breakMinutes = breakMinutes;
		this.windowStartTime = windowStartTime;
		this.windowEndTime = windowEndTime;
		this.effectiveFrom = effectiveFrom;
		this.effectiveTo = effectiveTo;
	}

	public void replaceDays(Set<DayOfWeek> replacement) {
		requireDraft();
		days.clear();
		replacement.stream()
				.sorted(Comparator.comparingInt(DayOfWeek::getValue))
				.map(day -> FieldSlotPlanDay.create(this, day))
				.forEach(days::add);
	}

	public void replaceTemplates(List<TemplateDefinition> replacement) {
		requireDraft();
		templates.clear();
		replacement.stream()
				.sorted(Comparator.comparingInt(TemplateDefinition::displayOrder))
				.map(definition -> FieldSlotTemplate.create(
						this,
						definition.startTime(),
						definition.priceAmount(),
						definition.bookable(),
						definition.displayOrder()))
				.forEach(templates::add);
	}

	public void copyScheduleFrom(FieldSlotPlan source) {
		replaceDays(source.getDayValues());
		replaceTemplates(source.templates.stream()
				.map(template -> new TemplateDefinition(
						template.getStartTime(),
						template.getPriceAmount(),
						template.isBookable(),
						template.getDisplayOrder()))
				.toList());
	}

	public void publish() {
		requireDraft();
		status = FieldSlotPlanStatus.PUBLISHED;
	}

	public void deactivate() {
		if (status == FieldSlotPlanStatus.DRAFT) {
			throw new IllegalStateException("Draft slot plans should be deleted instead of deactivated");
		}
		status = FieldSlotPlanStatus.INACTIVE;
	}

	public void endBefore(LocalDate nextEffectiveFrom) {
		if (status != FieldSlotPlanStatus.PUBLISHED) {
			throw new IllegalStateException("Only published source plans can be superseded");
		}
		LocalDate endDate = nextEffectiveFrom.minusDays(1);
		if (effectiveTo == null || effectiveTo.isAfter(endDate)) {
			effectiveTo = endDate;
		}
	}

	public LocalTime calculateEndTime(LocalTime startTime) {
		return startTime.plusMinutes(durationMinutes);
	}

	public boolean isEffectiveOn(LocalDate date) {
		return !date.isBefore(effectiveFrom) && (effectiveTo == null || !date.isAfter(effectiveTo));
	}

	public boolean appliesOn(DayOfWeek dayOfWeek) {
		return days.stream().anyMatch(day -> day.getDayOfWeek() == dayOfWeek);
	}

	public Set<DayOfWeek> getDayValues() {
		Set<DayOfWeek> values = new LinkedHashSet<>();
		days.stream()
				.sorted(Comparator.comparingInt(day -> day.getDayOfWeek().getValue()))
				.map(FieldSlotPlanDay::getDayOfWeek)
				.forEach(values::add);
		return Set.copyOf(values);
	}

	public void requireDraft() {
		if (status != null && status != FieldSlotPlanStatus.DRAFT) {
			throw new IllegalStateException("Only draft slot plans can change structure");
		}
	}

	public Long getId() {
		return id;
	}

	public Field getField() {
		return field;
	}

	public FieldSlotPlan getSourcePlan() {
		return sourcePlan;
	}

	public String getName() {
		return name;
	}

	public int getDurationMinutes() {
		return durationMinutes;
	}

	public int getBreakMinutes() {
		return breakMinutes;
	}

	public LocalTime getWindowStartTime() {
		return windowStartTime;
	}

	public LocalTime getWindowEndTime() {
		return windowEndTime;
	}

	public LocalDate getEffectiveFrom() {
		return effectiveFrom;
	}

	public LocalDate getEffectiveTo() {
		return effectiveTo;
	}

	public FieldSlotPlanStatus getStatus() {
		return status;
	}

	public Set<FieldSlotPlanDay> getDays() {
		return Set.copyOf(days);
	}

	public List<FieldSlotTemplate> getTemplates() {
		return List.copyOf(templates);
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	public Instant getUpdatedAt() {
		return updatedAt;
	}

	public long getVersion() {
		return version;
	}

	public record TemplateDefinition(
			LocalTime startTime,
			BigDecimal priceAmount,
			boolean bookable,
			int displayOrder) {
	}
}
