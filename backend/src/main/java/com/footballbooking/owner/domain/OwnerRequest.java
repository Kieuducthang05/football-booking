package com.footballbooking.owner.domain;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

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
import jakarta.persistence.OneToMany;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

@Entity
@Table(name = "owner_requests")
public class OwnerRequest {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "user_id", nullable = false)
	private User user;

	@Column(name = "business_name", nullable = false, length = 150)
	private String businessName;

	@Column(name = "contact_phone", nullable = false, length = 20)
	private String contactPhone;

	@Column(name = "representative_name", length = 100)
	private String representativeName;

	@Column(name = "contact_email", length = 150)
	private String contactEmail;

	@Column(name = "address_line", length = 255)
	private String addressLine;

	@Column(length = 100)
	private String ward;

	@Column(length = 100)
	private String district;

	@Column(length = 100)
	private String city;

	@Column(name = "google_maps_url", length = 2048)
	private String googleMapsUrl;

	@Column(name = "location_note", length = 500)
	private String locationNote;

	@Column(name = "business_description", length = 1000)
	private String businessDescription;

	@JdbcTypeCode(SqlTypes.JSON)
	@Column(name = "verification_documents", nullable = false, columnDefinition = "jsonb")
	private List<String> verificationDocuments = new ArrayList<>();

	@OneToMany(mappedBy = "ownerRequest", fetch = FetchType.LAZY)
	private List<OwnerRequestEvidence> evidences = new ArrayList<>();

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private OwnerRequestStatus status;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "reviewed_by")
	private User reviewedBy;

	@Column(name = "reviewed_at")
	private Instant reviewedAt;

	@Column(name = "rejection_reason", length = 500)
	private String rejectionReason;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	@Version
	@Column(nullable = false)
	private long version;

	protected OwnerRequest() {
	}

	private OwnerRequest(
			User user,
			String businessName,
			String contactPhone,
			List<String> verificationDocuments,
			String representativeName,
			String contactEmail,
			String addressLine,
			String ward,
			String district,
			String city,
			String googleMapsUrl,
			String locationNote,
			String businessDescription) {
		this.user = user;
		this.businessName = businessName;
		this.contactPhone = contactPhone;
		this.verificationDocuments = new ArrayList<>(verificationDocuments);
		this.representativeName = representativeName;
		this.contactEmail = contactEmail;
		this.addressLine = addressLine;
		this.ward = ward;
		this.district = district;
		this.city = city;
		this.googleMapsUrl = googleMapsUrl;
		this.locationNote = locationNote;
		this.businessDescription = businessDescription;
		this.status = OwnerRequestStatus.PENDING;
	}

	public static OwnerRequest create(
			User user,
			String businessName,
			String contactPhone,
			List<String> verificationDocuments,
			String representativeName,
			String contactEmail,
			String addressLine,
			String ward,
			String district,
			String city,
			String googleMapsUrl,
			String locationNote,
			String businessDescription) {
		return new OwnerRequest(user, businessName, contactPhone, verificationDocuments,
				representativeName, contactEmail, addressLine, ward, district, city,
				googleMapsUrl, locationNote, businessDescription);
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

	public void approve(User reviewer, Instant reviewedAt) {
		requirePending();
		status = OwnerRequestStatus.APPROVED;
		this.reviewedBy = reviewer;
		this.reviewedAt = reviewedAt;
	}

	public void reject(User reviewer, Instant reviewedAt, String reason) {
		requirePending();
		status = OwnerRequestStatus.REJECTED;
		this.reviewedBy = reviewer;
		this.reviewedAt = reviewedAt;
		this.rejectionReason = reason;
	}

	public void cancel() {
		requirePending();
		status = OwnerRequestStatus.CANCELLED;
	}

	private void requirePending() {
		if (status != OwnerRequestStatus.PENDING) {
			throw new IllegalStateException("Only a pending owner request can be updated");
		}
	}

	public Long getId() {
		return id;
	}

	public User getUser() {
		return user;
	}

	public String getBusinessName() {
		return businessName;
	}

	public String getContactPhone() {
		return contactPhone;
	}

	public String getRepresentativeName() { return representativeName; }
	public String getContactEmail() { return contactEmail; }
	public String getAddressLine() { return addressLine; }
	public String getWard() { return ward; }
	public String getDistrict() { return district; }
	public String getCity() { return city; }
	public String getGoogleMapsUrl() { return googleMapsUrl; }
	public String getLocationNote() { return locationNote; }
	public String getBusinessDescription() { return businessDescription; }

	public List<String> getVerificationDocuments() {
		return Collections.unmodifiableList(verificationDocuments);
	}

	public List<OwnerRequestEvidence> getEvidences() {
		return Collections.unmodifiableList(evidences);
	}

	public OwnerRequestStatus getStatus() {
		return status;
	}

	public User getReviewedBy() {
		return reviewedBy;
	}

	public Instant getReviewedAt() {
		return reviewedAt;
	}

	public String getRejectionReason() {
		return rejectionReason;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	public Instant getUpdatedAt() {
		return updatedAt;
	}
}
