package com.footballbooking.payment.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;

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
@Table(name = "refunds")
public class Refund {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "payment_id", nullable = false, updatable = false)
	private Payment payment;

	@Column(name = "original_paid_amount", nullable = false, precision = 14, scale = 2, updatable = false)
	private BigDecimal originalPaidAmount;

	@Column(nullable = false, precision = 14, scale = 2, updatable = false)
	private BigDecimal amount;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 30, updatable = false)
	private PaymentMethod method;

	@Enumerated(EnumType.STRING)
	@Column(length = 30, updatable = false)
	private PaymentProvider provider;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 30)
	private RefundStatus status;

	@Column(name = "attempt_reference", nullable = false, length = 96, updatable = false)
	private String attemptReference;

	@Column(name = "provider_reference", length = 128)
	private String providerReference;

	@Column(name = "provider_refund_id", length = 128)
	private String providerRefundId;

	@Column(name = "evidence_reference", length = 256)
	private String evidenceReference;

	@Column(length = 1000, updatable = false)
	private String reason;

	@Column(name = "failure_reason", length = 1000)
	private String failureReason;

	@Column(name = "review_reason", length = 1000)
	private String reviewReason;

	@Column(name = "acknowledged_at")
	private Instant acknowledgedAt;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	@Version
	@Column(nullable = false)
	private long version;

	protected Refund() {
	}

	private Refund(
			Payment payment,
			BigDecimal amount,
			String attemptReference,
			String reason,
			Instant createdAt) {
		this.payment = Objects.requireNonNull(payment, "payment");
		if (payment.getStatus() != PaymentStatus.PAID) {
			throw new IllegalArgumentException("Refund intent requires a PAID payment");
		}
		this.originalPaidAmount = requirePositiveWholeVnd(payment.getAmount(), "original paid amount");
		this.amount = requirePositiveWholeVnd(amount, "refund amount");
		if (this.amount.compareTo(this.originalPaidAmount) > 0) {
			throw new IllegalArgumentException("Refund amount cannot exceed original paid amount");
		}
		this.method = payment.getMethod();
		this.provider = payment.getProvider();
		this.status = RefundStatus.REFUND_PENDING;
		this.attemptReference = requireText(attemptReference, "attempt reference");
		this.reason = normalize(reason);
		this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
		this.updatedAt = createdAt;
	}

	public static Refund createPending(
			Payment payment,
			BigDecimal amount,
			String attemptReference,
			String reason,
			Instant createdAt) {
		return new Refund(payment, amount, attemptReference, reason, createdAt);
	}

	@PrePersist
	void prePersist() {
		if (createdAt == null) {
			createdAt = Instant.now();
		}
		if (updatedAt == null) {
			updatedAt = createdAt;
		}
	}

	@PreUpdate
	void preUpdate() {
		updatedAt = Instant.now();
	}

	public void markRefunded(
			String providerReference,
			String providerRefundId,
			String evidenceReference,
			Instant acknowledgedAt) {
		requireStatus(RefundStatus.REFUND_PENDING);
		if (provider != null) {
			this.providerReference = requireText(providerReference, "provider reference");
		}
		else if (providerReference != null) {
			throw new IllegalArgumentException("Cash refunds cannot carry a provider reference");
		}
		this.providerRefundId = normalize(providerRefundId);
		this.evidenceReference = requireText(evidenceReference, "evidence reference");
		this.acknowledgedAt = Objects.requireNonNull(acknowledgedAt, "acknowledgedAt");
		this.failureReason = null;
		this.reviewReason = null;
		this.status = RefundStatus.REFUNDED;
	}

	public void markFailed(String reason) {
		requireStatus(RefundStatus.REFUND_PENDING);
		this.failureReason = requireText(reason, "failure reason");
		this.status = RefundStatus.REFUND_FAILED;
	}

	public void markNeedsReview(String reason) {
		if (status == RefundStatus.REFUNDED) {
			throw new IllegalStateException("A provider-acknowledged refund cannot be downgraded");
		}
		this.reviewReason = requireText(reason, "review reason");
		this.status = RefundStatus.NEEDS_REVIEW;
	}

	private void requireStatus(RefundStatus required) {
		if (status != required) {
			throw new IllegalStateException(
					"Refund cannot transition from %s; expected %s".formatted(status, required));
		}
	}

	private static BigDecimal requirePositiveWholeVnd(BigDecimal value, String name) {
		if (value == null || value.signum() <= 0 || value.stripTrailingZeros().scale() > 0) {
			throw new IllegalArgumentException(name + " must be positive whole VND");
		}
		return value;
	}

	private static String requireText(String value, String name) {
		String normalized = normalize(value);
		if (normalized == null) {
			throw new IllegalArgumentException(name + " is required");
		}
		return normalized;
	}

	private static String normalize(String value) {
		if (value == null || value.isBlank()) {
			return null;
		}
		return value.trim().replaceAll("\\s+", " ");
	}

	public Long getId() {
		return id;
	}

	public Payment getPayment() {
		return payment;
	}

	public BigDecimal getOriginalPaidAmount() {
		return originalPaidAmount;
	}

	public BigDecimal getAmount() {
		return amount;
	}

	public PaymentMethod getMethod() {
		return method;
	}

	public PaymentProvider getProvider() {
		return provider;
	}

	public RefundStatus getStatus() {
		return status;
	}

	public String getAttemptReference() {
		return attemptReference;
	}

	public String getProviderReference() {
		return providerReference;
	}

	public String getProviderRefundId() {
		return providerRefundId;
	}

	public String getEvidenceReference() {
		return evidenceReference;
	}

	public String getReason() {
		return reason;
	}

	public String getFailureReason() {
		return failureReason;
	}

	public String getReviewReason() {
		return reviewReason;
	}

	public Instant getAcknowledgedAt() {
		return acknowledgedAt;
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
}
