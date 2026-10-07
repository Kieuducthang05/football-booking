package com.footballbooking.payment.application;

import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.footballbooking.payment.api.VnPayIpnResponse;
import com.footballbooking.payment.api.VnPayReturnResponse;
import com.footballbooking.payment.domain.Payment;
import com.footballbooking.payment.domain.PaymentAttempt;
import com.footballbooking.payment.domain.PaymentMethod;
import com.footballbooking.payment.domain.PaymentProvider;
import com.footballbooking.payment.domain.ProviderEventEffectStatus;
import com.footballbooking.payment.domain.ProviderEventResult;
import com.footballbooking.payment.domain.ProviderEventVerificationStatus;
import com.footballbooking.payment.infrastructure.PaymentAttemptRepository;
import com.footballbooking.payment.infrastructure.ProviderEventEvidenceStore;
import com.footballbooking.payment.infrastructure.ProviderEventEvidenceStore.EventClaim;
import com.footballbooking.payment.infrastructure.ProviderEventEvidenceStore.ProviderEventRecord;
import com.footballbooking.payment.infrastructure.ProviderEventEvidenceStore.RawEvidence;

@Service
public class VnPayObservationService {

	private final PaymentGateway gateway;
	private final PaymentAttemptRepository attemptRepository;
	private final ProviderEventEvidenceStore evidenceStore;
	private final Clock clock;

	public VnPayObservationService(
			PaymentGateway gateway,
			PaymentAttemptRepository attemptRepository,
			ProviderEventEvidenceStore evidenceStore,
			Clock clock) {
		this.gateway = gateway;
		this.attemptRepository = attemptRepository;
		this.evidenceStore = evidenceStore;
		this.clock = clock;
	}

	@Transactional
	public IngestedObservation recordIpn(Map<String, String> parameters) {
		Instant receivedAt = clock.instant();
		GatewayObservation observation = gateway.inspectObservation(parameters);
		PaymentAttempt attempt = resolveAttemptAfterTrustChecks(observation);
		String rejectionReason = rejectionReason(observation, attempt);
		boolean verified = rejectionReason == null;
		ProviderEventEffectStatus effectStatus = verified
				&& observation.result() == ProviderEventResult.SUCCESS
						? ProviderEventEffectStatus.PENDING_S2_03
						: ProviderEventEffectStatus.NOT_APPLICABLE;

		String rawEvidenceHash = gateway.rawEvidenceHash(parameters);
		// Untrusted deliveries must not pre-claim the fingerprint of a later
		// authentic VNPay delivery carrying the same signed fields.
		String eventFingerprint = observation.signatureVerified()
				? observation.canonicalPayloadHash()
				: rawEvidenceHash;
		ProviderEventRecord event = new ProviderEventRecord(
				UUID.randomUUID(),
				eventFingerprint,
				attempt == null ? null : attempt.getId(),
				attempt == null ? null : attempt.getPayment().getId(),
				observation.merchantAccountFingerprint(),
				observation.merchantTransactionReference(),
				observation.providerTransactionId(),
				observation.providerPayDate(),
				observation.amount(),
				observation.currency(),
				observation.responseCode(),
				observation.transactionStatus(),
				observation.signatureVerified(),
				verified ? ProviderEventVerificationStatus.VERIFIED : ProviderEventVerificationStatus.REJECTED,
				observation.result(),
				rejectionReason,
				effectStatus,
				observation.canonicalPayloadHash(),
				receivedAt);
		RawEvidence rawEvidence = new RawEvidence(
				gateway.redactRawEvidence(parameters),
				rawEvidenceHash,
				receivedAt.plus(gateway.rawEvidenceRetention()));
		EventClaim claim = evidenceStore.record(event, rawEvidence);

		if (!claim.firstReceipt()) {
			return new IngestedObservation(claim.eventId(), new VnPayIpnResponse("02", "Request already recorded"));
		}
		if (verified) {
			return new IngestedObservation(claim.eventId(), new VnPayIpnResponse("00", "Observation recorded"));
		}
		return new IngestedObservation(claim.eventId(), switch (rejectionReason) {
			case "INVALID_SIGNATURE" -> new VnPayIpnResponse("97", "Invalid signature");
			case "UNKNOWN_REFERENCE" -> new VnPayIpnResponse("01", "Transaction reference not found");
			case "AMOUNT_MISMATCH" -> new VnPayIpnResponse("04", "Invalid amount");
			default -> new VnPayIpnResponse("99", "Observation rejected");
		});
	}

	@Transactional(readOnly = true)
	public VnPayReturnResponse inspectBrowserReturn(Map<String, String> parameters) {
		GatewayObservation observation = gateway.inspectObservation(parameters);
		PaymentAttempt attempt = resolveAttemptAfterTrustChecks(observation);
		boolean referenceRecognized = attempt != null;
		boolean fullyVerified = rejectionReason(observation, attempt) == null;
		return new VnPayReturnResponse(
				observation.signatureVerified(),
				referenceRecognized,
				fullyVerified ? observation.result().name() : ProviderEventResult.UNKNOWN.name());
	}

	public record IngestedObservation(UUID eventId, VnPayIpnResponse acknowledgment) {}

	private PaymentAttempt resolveAttemptAfterTrustChecks(GatewayObservation observation) {
		if (!observation.structurallyValid()
				|| !observation.signatureVerified()
				|| !observation.merchantMatches()
				|| observation.merchantTransactionReference() == null) {
			return null;
		}
		return attemptRepository.findVnPayByMerchantTransactionReference(
				observation.merchantTransactionReference()).orElse(null);
	}

	private String rejectionReason(
			GatewayObservation observation,
			PaymentAttempt attempt) {
		if (!observation.signatureVerified()) {
			return "INVALID_SIGNATURE";
		}
		if (!observation.structurallyValid()) {
			return "MALFORMED_PAYLOAD";
		}
		if (!observation.merchantMatches()) {
			return "MERCHANT_MISMATCH";
		}
		if (attempt == null) {
			return "UNKNOWN_REFERENCE";
		}
		Payment payment = attempt.getPayment();
		if (payment.getMethod() != PaymentMethod.VNPAY
				|| payment.getProvider() != PaymentProvider.VNPAY
				|| payment.getBooking() == null
				|| payment.getBooking().getId() == null
				|| !attempt.getMerchantAccountFingerprint().equals(gateway.merchantAccountFingerprint())) {
			return "PAYMENT_RELATION_MISMATCH";
		}
		if (observation.amount() == null
				|| attempt.getExpectedAmount().compareTo(observation.amount()) != 0
				|| payment.getAmount().compareTo(observation.amount()) != 0) {
			return "AMOUNT_MISMATCH";
		}
		if (!attempt.getCurrency().equals(observation.currency())) {
			return "CURRENCY_MISMATCH";
		}
		return null;
	}
}
