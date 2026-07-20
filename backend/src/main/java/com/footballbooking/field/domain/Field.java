package com.footballbooking.field.domain;

import java.time.Instant;

import com.footballbooking.stadium.domain.Stadium;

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
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

@Entity
@Table(name = "fields")
public class Field {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "stadium_id", nullable = false)
	private Stadium stadium;

	@Column(nullable = false, length = 150)
	private String name;

	@Enumerated(EnumType.STRING)
	@Column(name = "field_type", nullable = false, length = 30)
	private FieldType fieldType;

	@Column(name = "surface_type", length = 100)
	private String surfaceType;

	private Integer capacity;

	@Column(length = 2000)
	private String description;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private FieldStatus status;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	@Version
	@Column(nullable = false)
	private long version;

	protected Field() {
	}

	private Field(
			Stadium stadium,
			String name,
			FieldType fieldType,
			String surfaceType,
			Integer capacity,
			String description) {
		this.stadium = stadium;
		this.name = name;
		this.fieldType = fieldType;
		this.surfaceType = surfaceType;
		this.capacity = capacity;
		this.description = description;
		this.status = FieldStatus.ACTIVE;
	}

	public static Field create(
			Stadium stadium,
			String name,
			FieldType fieldType,
			String surfaceType,
			Integer capacity,
			String description) {
		return new Field(stadium, name, fieldType, surfaceType, capacity, description);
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

	public void updateDetails(
			String name,
			FieldType fieldType,
			String surfaceType,
			Integer capacity,
			String description) {
		this.name = name;
		this.fieldType = fieldType;
		this.surfaceType = surfaceType;
		this.capacity = capacity;
		this.description = description;
	}

	public void changeStatus(FieldStatus status) {
		this.status = status;
	}

	public void deactivate() {
		status = FieldStatus.INACTIVE;
	}

	public boolean isActive() {
		return status == FieldStatus.ACTIVE;
	}

	public Long getId() {
		return id;
	}

	public Stadium getStadium() {
		return stadium;
	}

	public String getName() {
		return name;
	}

	public FieldType getFieldType() {
		return fieldType;
	}

	public String getSurfaceType() {
		return surfaceType;
	}

	public Integer getCapacity() {
		return capacity;
	}

	public String getDescription() {
		return description;
	}

	public FieldStatus getStatus() {
		return status;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	public Instant getUpdatedAt() {
		return updatedAt;
	}
}
