package com.footballbooking.payment.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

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
@Table(name = "payment_attempts")
public class PaymentAttempt {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "attempt_id", nullable = false, updatable = false, unique = true)
	private UUID attemptId;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "payment_id", nullable = false, updatable = false)
	private Payment payment;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 30, updatable = false)
	private PaymentProvider provider;

	@Column(name = "merchant_transaction_reference", nullable = false, length = 100, updatable = false)
	private String merchantTransactionReference;

	@Column(name = "merchant_account_fingerprint", nullable = false, length = 64, updatable = false)
	private String merchantAccountFingerprint;

	@Column(name = "expected_amount", nullable = false, precision = 14, scale = 2, updatable = false)
	private BigDecimal expectedAmount;

	@Column(nullable = false, length = 3, updatable = false)
	private String currency;

	@Column(name = "request_ip_address", nullable = false, length = 45, updatable = false)
	private String requestIpAddress;

	@Column(name = "request_created_at", nullable = false, updatable = false)
	private Instant requestCreatedAt;

	@Column(name = "request_expires_at", nullable = false, updatable = false)
	private Instant requestExpiresAt;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	protected PaymentAttempt() {
	}

	private PaymentAttempt(
			Payment payment,
			UUID attemptId,
			String merchantTransactionReference,
			String merchantAccountFingerprint,
			String requestIpAddress,
			Instant requestCreatedAt,
			Instant requestExpiresAt) {
		this.payment = Objects.requireNonNull(payment, "payment");
		this.attemptId = Objects.requireNonNull(attemptId, "attemptId");
		this.provider = PaymentProvider.VNPAY;
		this.merchantTransactionReference = requireText(merchantTransactionReference, "merchantTransactionReference");
		this.merchantAccountFingerprint = requireText(merchantAccountFingerprint, "merchantAccountFingerprint");
		this.expectedAmount = requireWholeVnd(payment.getAmount());
		this.currency = "VND";
		this.requestIpAddress = requireText(requestIpAddress, "requestIpAddress");
		this.requestCreatedAt = Objects.requireNonNull(requestCreatedAt, "requestCreatedAt");
		this.requestExpiresAt = Objects.requireNonNull(requestExpiresAt, "requestExpiresAt");
		if (!requestExpiresAt.isAfter(requestCreatedAt)) {
			throw new IllegalArgumentException("Payment attempt expiry must be after creation");
		}
		this.createdAt = requestCreatedAt;
	}

	public static PaymentAttempt createVnPay(
			Payment payment,
			UUID attemptId,
			String merchantTransactionReference,
			String merchantAccountFingerprint,
			String requestIpAddress,
			Instant requestCreatedAt,
			Instant requestExpiresAt) {
		return new PaymentAttempt(
				payment,
				attemptId,
				merchantTransactionReference,
				merchantAccountFingerprint,
				requestIpAddress,
				requestCreatedAt,
				requestExpiresAt);
	}

	private static BigDecimal requireWholeVnd(BigDecimal amount) {
		if (amount == null || amount.signum() <= 0 || amount.stripTrailingZeros().scale() > 0) {
			throw new IllegalArgumentException("Payment attempt amount must be positive whole VND");
		}
		return amount;
	}

	private static String requireText(String value, String field) {
		if (value == null || value.isBlank()) {
			throw new IllegalArgumentException(field + " must not be blank");
		}
		return value;
	}

	public Long getId() { return id; }
	public UUID getAttemptId() { return attemptId; }
	public Payment getPayment() { return payment; }
	public PaymentProvider getProvider() { return provider; }
	public String getMerchantTransactionReference() { return merchantTransactionReference; }
	public String getMerchantAccountFingerprint() { return merchantAccountFingerprint; }
	public BigDecimal getExpectedAmount() { return expectedAmount; }
	public String getCurrency() { return currency; }
	public String getRequestIpAddress() { return requestIpAddress; }
	public Instant getRequestCreatedAt() { return requestCreatedAt; }
	public Instant getRequestExpiresAt() { return requestExpiresAt; }
	public Instant getCreatedAt() { return createdAt; }
}
