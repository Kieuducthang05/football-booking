package com.footballbooking.stadium.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import com.footballbooking.user.domain.User;
import com.footballbooking.owner.domain.OwnerRequest;
import com.footballbooking.owner.domain.OwnerRequestEvidence;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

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

	@Column(length = 100)
	private String district;

	@Column(nullable = false, length = 100)
	private String city;

	@Column(precision = 9, scale = 6)
	private BigDecimal latitude;

	@Column(precision = 10, scale = 7)
	private BigDecimal longitude;

	@Column(nullable = false, length = 20)
	private String phone;

	@Column(name = "representative_name", length = 100)
	private String representativeName;

	@Column(name = "contact_email", length = 150)
	private String contactEmail;

	@Column(name = "google_maps_url", length = 2048)
	private String googleMapsUrl;

	@Column(name = "location_note", length = 500)
	private String locationNote;

	@JdbcTypeCode(SqlTypes.JSON)
	@Column(name = "verification_documents", nullable = false, columnDefinition = "jsonb")
	private List<String> verificationDocuments = new ArrayList<>();

	@OneToMany(mappedBy = "stadium", fetch = FetchType.LAZY)
	private List<OwnerRequestEvidence> evidences = new ArrayList<>();

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "reviewed_by")
	private User reviewedBy;

	@Column(name = "reviewed_at")
	private Instant reviewedAt;

	@Column(name = "rejection_reason", length = 1000)
	private String rejectionReason;

	@Column(name = "source_owner_request_id")
	private Long sourceOwnerRequestId;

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

	private Stadium(
			User owner,
			String name,
			String description,
			String address,
			String ward,
			String district,
			String city,
			String phone,
			String representativeName,
			String contactEmail,
			String googleMapsUrl,
			String locationNote,
			List<String> verificationDocuments,
			StadiumStatus status,
			User reviewedBy,
			Instant reviewedAt,
			Long sourceOwnerRequestId) {
		this.owner = owner;
		this.name = name;
		this.description = description;
		this.address = address;
		this.ward = ward;
		this.district = district;
		this.city = city;
		this.phone = phone;
		this.representativeName = representativeName;
		this.contactEmail = contactEmail;
		this.googleMapsUrl = googleMapsUrl;
		this.locationNote = locationNote;
		this.verificationDocuments = new ArrayList<>(verificationDocuments);
		this.status = status;
		this.reviewedBy = reviewedBy;
		this.reviewedAt = reviewedAt;
		this.sourceOwnerRequestId = sourceOwnerRequestId;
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

	public static Stadium submitForApproval(
			User owner,
			String name,
			String description,
			String address,
			String ward,
			String district,
			String city,
			String phone,
			String representativeName,
			String contactEmail,
			String googleMapsUrl,
			String locationNote,
			List<String> verificationDocuments) {
		return new Stadium(owner, name, description, address, ward, district, city, phone,
				representativeName, contactEmail, googleMapsUrl, locationNote,
				verificationDocuments, StadiumStatus.PENDING_APPROVAL, null, null, null);
	}

	public static Stadium fromApprovedOwnerRequest(
			OwnerRequest request,
			User reviewer,
			Instant reviewedAt) {
		String address = request.getAddressLine() == null
				? request.getBusinessName() : request.getAddressLine();
		String city = request.getCity() == null ? "Chưa cập nhật" : request.getCity();
		return new Stadium(
				request.getUser(),
				request.getBusinessName(),
				request.getBusinessDescription(),
				address,
				request.getWard(),
				request.getDistrict(),
				city,
				request.getContactPhone(),
				request.getRepresentativeName(),
				request.getContactEmail(),
				request.getGoogleMapsUrl(),
				request.getLocationNote(),
				request.getVerificationDocuments(),
				StadiumStatus.ACTIVE,
				reviewer,
				reviewedAt,
				request.getId());
	}

	public void addEvidence(OwnerRequestEvidence evidence) {
		evidences.add(evidence);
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

	public void approve(User reviewer, Instant reviewedAt) {
		status = StadiumStatus.ACTIVE;
		this.reviewedBy = reviewer;
		this.reviewedAt = reviewedAt;
		this.rejectionReason = null;
	}

	public void reject(User reviewer, Instant reviewedAt, String reason) {
		status = StadiumStatus.REJECTED;
		this.reviewedBy = reviewer;
		this.reviewedAt = reviewedAt;
		this.rejectionReason = reason;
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

	public String getRepresentativeName() { return representativeName; }
	public String getContactEmail() { return contactEmail; }
	public String getGoogleMapsUrl() { return googleMapsUrl; }
	public String getLocationNote() { return locationNote; }
	public List<String> getVerificationDocuments() {
		return Collections.unmodifiableList(verificationDocuments);
	}
	public List<OwnerRequestEvidence> getEvidences() {
		return Collections.unmodifiableList(evidences);
	}
	public User getReviewedBy() { return reviewedBy; }
	public Instant getReviewedAt() { return reviewedAt; }
	public String getRejectionReason() { return rejectionReason; }
	public Long getSourceOwnerRequestId() { return sourceOwnerRequestId; }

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
