package com.footballbooking.payment.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "payment_provider_events")
public class PaymentProviderEvent {

	@Id
	@Column(name = "event_id", nullable = false, updatable = false)
	private UUID eventId;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 30, updatable = false)
	private PaymentProvider provider;

	@Column(name = "event_fingerprint", nullable = false, length = 64, updatable = false)
	private String eventFingerprint;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "attempt_id", updatable = false)
	private PaymentAttempt attempt;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "payment_id", updatable = false)
	private Payment payment;

	@Column(name = "merchant_account_fingerprint", length = 64, updatable = false)
	private String merchantAccountFingerprint;

	@Column(name = "merchant_transaction_reference", length = 100, updatable = false)
	private String merchantTransactionReference;

	@Column(name = "provider_transaction_id", length = 128, updatable = false)
	private String providerTransactionId;

	@Column(name = "provider_pay_date", length = 14, updatable = false)
	private String providerPayDate;

	@Column(precision = 14, scale = 2, updatable = false)
	private BigDecimal amount;

	@Column(length = 3, updatable = false)
	private String currency;

	@Column(name = "response_code", length = 20, updatable = false)
	private String responseCode;

	@Column(name = "transaction_status", length = 20, updatable = false)
	private String transactionStatus;

	@Column(name = "signature_verified", nullable = false, updatable = false)
	private boolean signatureVerified;

	@Enumerated(EnumType.STRING)
	@Column(name = "verification_status", nullable = false, length = 20, updatable = false)
	private ProviderEventVerificationStatus verificationStatus;

	@Enumerated(EnumType.STRING)
	@Column(name = "normalized_result", nullable = false, length = 20, updatable = false)
	private ProviderEventResult normalizedResult;

	@Column(name = "rejection_reason", length = 80, updatable = false)
	private String rejectionReason;

	@Enumerated(EnumType.STRING)
	@Column(name = "effect_status", nullable = false, length = 30)
	private ProviderEventEffectStatus effectStatus;

	@Column(name = "canonical_payload_hash", nullable = false, length = 64, updatable = false)
	private String canonicalPayloadHash;

	@Column(name = "first_received_at", nullable = false, updatable = false)
	private Instant firstReceivedAt;

	@Column(name = "last_received_at", nullable = false)
	private Instant lastReceivedAt;

	@Column(name = "receipt_count", nullable = false)
	private int receiptCount;

	protected PaymentProviderEvent() {
	}

	public UUID getEventId() { return eventId; }
	public PaymentProvider getProvider() { return provider; }
	public String getEventFingerprint() { return eventFingerprint; }
	public PaymentAttempt getAttempt() { return attempt; }
	public Payment getPayment() { return payment; }
	public String getMerchantTransactionReference() { return merchantTransactionReference; }
	public String getProviderTransactionId() { return providerTransactionId; }
	public String getMerchantAccountFingerprint() { return merchantAccountFingerprint; }
	public BigDecimal getAmount() { return amount; }
	public String getCurrency() { return currency; }
	public boolean isSignatureVerified() { return signatureVerified; }
	public ProviderEventVerificationStatus getVerificationStatus() { return verificationStatus; }
	public ProviderEventResult getNormalizedResult() { return normalizedResult; }
	public String getRejectionReason() { return rejectionReason; }
	public ProviderEventEffectStatus getEffectStatus() { return effectStatus; }
	public Instant getFirstReceivedAt() { return firstReceivedAt; }
	public Instant getLastReceivedAt() { return lastReceivedAt; }
	public int getReceiptCount() { return receiptCount; }
}
