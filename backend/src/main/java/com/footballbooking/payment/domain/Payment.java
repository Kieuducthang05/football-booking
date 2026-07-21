package com.footballbooking.payment.domain;

import java.math.BigDecimal;
import java.time.Instant;

import com.footballbooking.booking.domain.Booking;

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
@Table(name = "payments")
public class Payment {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "booking_id", nullable = false)
	private Booking booking;

	@Column(nullable = false, precision = 14, scale = 2)
	private BigDecimal amount;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 30)
	private PaymentMethod method;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private PaymentStatus status;

	@Enumerated(EnumType.STRING)
	@Column(length = 30)
	private PaymentProvider provider;

	@Column(name = "payment_reference", nullable = false, unique = true, length = 64)
	private String paymentReference;

	@Column(name = "provider_transaction_id", length = 128)
	private String providerTransactionId;

	@Column(name = "refund_reference", length = 64)
	private String refundReference;

	@Column(name = "paid_at")
	private Instant paidAt;

	@Column(name = "refunded_at")
	private Instant refundedAt;

	@Column(name = "failed_reason", length = 1000)
	private String failedReason;

	@Column(name = "refund_reason", length = 1000)
	private String refundReason;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	@Version
	@Column(nullable = false)
	private long version;

	protected Payment() {
	}

	private Payment(
			Booking booking,
			BigDecimal amount,
			PaymentMethod method,
			PaymentProvider provider,
			String paymentReference) {
		this.booking = booking;
		this.amount = amount;
		this.method = method;
		this.status = PaymentStatus.PENDING;
		this.provider = provider;
		this.paymentReference = paymentReference;
	}

	public static Payment create(
			Booking booking,
			BigDecimal amount,
			PaymentMethod method,
			String paymentReference) {
		return new Payment(booking, amount, method, method.provider(), paymentReference);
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

	public void markPaid(String transactionId, Instant paidAt) {
		requireStatus(PaymentStatus.PENDING);
		this.status = PaymentStatus.PAID;
		this.providerTransactionId = transactionId;
		this.paidAt = paidAt;
		this.failedReason = null;
	}

	public void markFailed(String transactionId, String reason) {
		requireStatus(PaymentStatus.PENDING);
		this.status = PaymentStatus.FAILED;
		this.providerTransactionId = transactionId;
		this.failedReason = reason;
	}

	public void cancel() {
		requireStatus(PaymentStatus.PENDING);
		this.status = PaymentStatus.CANCELLED;
	}

	public void refund(String refundReference, String reason, Instant refundedAt) {
		requireStatus(PaymentStatus.PAID);
		this.status = PaymentStatus.REFUNDED;
		this.refundReference = refundReference;
		this.refundReason = reason;
		this.refundedAt = refundedAt;
	}

	public void recordLatePaidAndRefunded(
			String transactionId,
			String refundReference,
			String reason,
			Instant occurredAt) {
		requireStatus(PaymentStatus.CANCELLED);
		this.status = PaymentStatus.REFUNDED;
		this.providerTransactionId = transactionId;
		this.paidAt = occurredAt;
		this.refundReference = refundReference;
		this.refundReason = reason;
		this.refundedAt = occurredAt;
	}

	private void requireStatus(PaymentStatus required) {
		if (status != required) {
			throw new IllegalStateException(
					"Payment cannot transition from %s; expected %s".formatted(status, required));
		}
	}

	public Long getId() {
		return id;
	}

	public Booking getBooking() {
		return booking;
	}

	public BigDecimal getAmount() {
		return amount;
	}

	public PaymentMethod getMethod() {
		return method;
	}

	public PaymentStatus getStatus() {
		return status;
	}

	public PaymentProvider getProvider() {
		return provider;
	}

	public String getPaymentReference() {
		return paymentReference;
	}

	public String getProviderTransactionId() {
		return providerTransactionId;
	}

	public String getRefundReference() {
		return refundReference;
	}

	public Instant getPaidAt() {
		return paidAt;
	}

	public Instant getRefundedAt() {
		return refundedAt;
	}

	public String getFailedReason() {
		return failedReason;
	}

	public String getRefundReason() {
		return refundReason;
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
