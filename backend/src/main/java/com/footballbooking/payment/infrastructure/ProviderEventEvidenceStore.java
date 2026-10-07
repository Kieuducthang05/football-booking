package com.footballbooking.payment.infrastructure;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import com.footballbooking.payment.domain.ProviderEventEffectStatus;
import com.footballbooking.payment.domain.ProviderEventResult;
import com.footballbooking.payment.domain.ProviderEventVerificationStatus;

@Repository
public class ProviderEventEvidenceStore {

	private final JdbcTemplate jdbcTemplate;

	public ProviderEventEvidenceStore(JdbcTemplate jdbcTemplate) {
		this.jdbcTemplate = jdbcTemplate;
	}

	@Transactional
	public EventClaim record(ProviderEventRecord event, RawEvidence rawEvidence) {
		int inserted = jdbcTemplate.update("""
				INSERT INTO payment_provider_events (
				    event_id, provider, event_fingerprint, attempt_id, payment_id,
				    merchant_account_fingerprint, merchant_transaction_reference,
				    provider_transaction_id, provider_pay_date, amount, currency,
				    response_code, transaction_status, signature_verified,
				    verification_status, normalized_result, rejection_reason,
				    effect_status, canonical_payload_hash,
				    first_received_at, last_received_at, receipt_count
				) VALUES (?, 'VNPAY', ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 1)
				ON CONFLICT (provider, event_fingerprint) DO NOTHING
				""",
				event.eventId(),
				event.eventFingerprint(),
				event.attemptDatabaseId(),
				event.paymentId(),
				event.merchantAccountFingerprint(),
				event.merchantTransactionReference(),
				event.providerTransactionId(),
				event.providerPayDate(),
				event.amount(),
				event.currency(),
				event.responseCode(),
				event.transactionStatus(),
				event.signatureVerified(),
				event.verificationStatus().name(),
				event.normalizedResult().name(),
				event.rejectionReason(),
				event.effectStatus().name(),
				event.canonicalPayloadHash(),
				Timestamp.from(event.receivedAt()),
				Timestamp.from(event.receivedAt()));

		if (inserted == 1) {
			jdbcTemplate.update("""
					INSERT INTO payment_provider_event_raw_evidence (
					    event_id, redacted_payload, payload_sha256, retained_at, purge_after
					) VALUES (?, ?, ?, ?, ?)
					""",
					event.eventId(),
					rawEvidence.redactedPayload(),
					rawEvidence.payloadSha256(),
					Timestamp.from(event.receivedAt()),
					Timestamp.from(rawEvidence.purgeAfter()));
			return new EventClaim(event.eventId(), true, 1);
		}

		jdbcTemplate.update("""
				UPDATE payment_provider_events
				SET receipt_count = receipt_count + 1,
				    last_received_at = GREATEST(last_received_at, ?)
				WHERE provider = 'VNPAY' AND event_fingerprint = ?
				""",
				Timestamp.from(event.receivedAt()),
				event.eventFingerprint());
		return jdbcTemplate.queryForObject("""
				SELECT event_id, receipt_count
				FROM payment_provider_events
				WHERE provider = 'VNPAY' AND event_fingerprint = ?
				""",
				(rs, rowNum) -> new EventClaim(
						rs.getObject("event_id", UUID.class),
						false,
						rs.getInt("receipt_count")),
				event.eventFingerprint());
	}

	public int purgeExpiredRawEvidence(Instant now) {
		return jdbcTemplate.update(
				"DELETE FROM payment_provider_event_raw_evidence WHERE purge_after <= ?",
				Timestamp.from(now));
	}

	/** Runs after a failed business transaction has rolled back; audit metadata only. */
	@Transactional
	public void recordEffectFailure(UUID eventId, Instant attemptedAt, String code) {
		jdbcTemplate.update("""
				UPDATE payment_provider_events
				SET last_effect_attempt_at = ?, effect_failure_code = ?
				WHERE event_id = ? AND effect_status = 'PENDING_S2_03'
				""", Timestamp.from(attemptedAt), code, eventId);
	}

	public record EventClaim(UUID eventId, boolean firstReceipt, int receiptCount) {
	}

	public record RawEvidence(
			String redactedPayload,
			String payloadSha256,
			Instant purgeAfter) {
	}

	public record ProviderEventRecord(
			UUID eventId,
			String eventFingerprint,
			Long attemptDatabaseId,
			Long paymentId,
			String merchantAccountFingerprint,
			String merchantTransactionReference,
			String providerTransactionId,
			String providerPayDate,
			BigDecimal amount,
			String currency,
			String responseCode,
			String transactionStatus,
			boolean signatureVerified,
			ProviderEventVerificationStatus verificationStatus,
			ProviderEventResult normalizedResult,
			String rejectionReason,
			ProviderEventEffectStatus effectStatus,
			String canonicalPayloadHash,
			Instant receivedAt) {
	}
}
