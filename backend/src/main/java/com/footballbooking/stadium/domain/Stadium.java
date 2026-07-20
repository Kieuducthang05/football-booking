package com.footballbooking.stadium.domain;

import java.math.BigDecimal;
import java.time.Instant;

import com.footballbooking.user.domain.User;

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
@Table(name = "stadiums")
public class Stadium {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "owner_id", nullable = false)
	private User owner;

	@Column(nullable = false, length = 150)
	private String name;

	@Column(length = 2000)
	private String description;

	@Column(nullable = false, length = 255)
	private String address;

	@Column(length = 100)
	private String ward;

	@Column(nullable = false, length = 100)
	private String district;

	@Column(nullable = false, length = 100)
	private String city;

	@Column(nullable = false, precision = 9, scale = 6)
	private BigDecimal latitude;

	@Column(nullable = false, precision = 10, scale = 7)
	private BigDecimal longitude;

	@Column(nullable = false, length = 20)
	private String phone;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 30)
	private StadiumStatus status;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	@Version
	@Column(nullable = false)
	private long version;

	protected Stadium() {
	}

	private Stadium(
			User owner,
			String name,
			String description,
			String address,
			String ward,
			String district,
			String city,
			BigDecimal latitude,
			BigDecimal longitude,
			String phone,
			StadiumStatus status) {
		this.owner = owner;
		this.name = name;
		this.description = description;
		this.address = address;
		this.ward = ward;
		this.district = district;
		this.city = city;
		this.latitude = latitude;
		this.longitude = longitude;
		this.phone = phone;
		this.status = status;
	}

	public static Stadium create(
			User owner,
			String name,
			String description,
			String address,
			String ward,
			String district,
			String city,
			BigDecimal latitude,
			BigDecimal longitude,
			String phone,
			StadiumStatus status) {
		return new Stadium(
				owner, name, description, address, ward, district, city,
				latitude, longitude, phone, status);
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
			String description,
			String address,
			String ward,
			String district,
			String city,
			BigDecimal latitude,
			BigDecimal longitude,
			String phone) {
		this.name = name;
		this.description = description;
		this.address = address;
		this.ward = ward;
		this.district = district;
		this.city = city;
		this.latitude = latitude;
		this.longitude = longitude;
		this.phone = phone;
	}

	public void changeStatus(StadiumStatus status) {
		this.status = status;
	}

	public void deactivate() {
		status = StadiumStatus.INACTIVE;
	}

	public Long getId() {
		return id;
	}

	public User getOwner() {
		return owner;
	}

	public String getName() {
		return name;
	}

	public String getDescription() {
		return description;
	}

	public String getAddress() {
		return address;
	}

	public String getWard() {
		return ward;
	}

	public String getDistrict() {
		return district;
	}

	public String getCity() {
		return city;
	}

	public BigDecimal getLatitude() {
		return latitude;
	}

	public BigDecimal getLongitude() {
		return longitude;
	}

	public String getPhone() {
		return phone;
	}

	public StadiumStatus getStatus() {
		return status;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	public Instant getUpdatedAt() {
		return updatedAt;
	}
}
