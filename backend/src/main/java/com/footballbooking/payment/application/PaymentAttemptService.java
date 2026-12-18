package com.footballbooking.payment.application;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.footballbooking.payment.domain.Payment;
import com.footballbooking.payment.domain.PaymentAttempt;
import com.footballbooking.payment.domain.PaymentMethod;
import com.footballbooking.payment.infrastructure.PaymentAttemptRepository;

@Service
public class PaymentAttemptService {

	private final PaymentAttemptRepository attemptRepository;
	private final PaymentGateway gateway;
	private final Clock clock;

	public PaymentAttemptService(
			PaymentAttemptRepository attemptRepository,
			PaymentGateway gateway,
			Clock clock) {
		this.attemptRepository = attemptRepository;
		this.gateway = gateway;
		this.clock = clock;
	}

	public PaymentAttempt createInitialAttempt(Payment payment, String requestIpAddress) {
		if (gateway.provider() == com.footballbooking.payment.domain.PaymentProvider.MOCK) {
			throw new com.footballbooking.common.exception.BusinessException("MOCK_CHECKOUT_NOT_AVAILABLE",
					"Mock checkout is not enabled by the BD-02 observation foundation", org.springframework.http.HttpStatus.CONFLICT);
		}
		if (payment.getMethod() != PaymentMethod.VNPAY || payment.getProvider() != gateway.provider()) {
			throw new IllegalArgumentException("Only VNPay payments can create a VNPay attempt");
		}
		UUID attemptId = UUID.randomUUID();
		Instant createdAt = clock.instant();
		Instant expiresAt = createdAt.plus(gateway.checkoutDuration());
		Instant bookingExpiry = payment.getBooking().getExpiresAt();
		if (bookingExpiry != null && bookingExpiry.isAfter(createdAt) && bookingExpiry.isBefore(expiresAt)) {
			expiresAt = bookingExpiry;
		}
		PaymentAttempt attempt = PaymentAttempt.createVnPay(
				payment,
				attemptId,
				"FB" + attemptId.toString().replace("-", "").toUpperCase(),
				gateway.merchantAccountFingerprint(),
				normalizeIpAddress(requestIpAddress),
				createdAt,
				expiresAt);
		return attemptRepository.saveAndFlush(attempt);
	}

	public Optional<PaymentAttempt> latestAttempt(Payment payment) {
		if (payment.getId() == null || payment.getMethod() != PaymentMethod.VNPAY) {
			return Optional.empty();
		}
		return attemptRepository.findFirstByPaymentIdOrderByCreatedAtDescIdDesc(payment.getId());
	}

	public String checkoutUrl(PaymentAttempt attempt) {
		return gateway.createCheckout(attempt).url();
	}

	private String normalizeIpAddress(String value) {
		if (value == null || value.isBlank()) {
			return "0.0.0.0";
		}
		String normalized = value.trim();
		if (normalized.length() > 45 || !normalized.matches("[0-9A-Fa-f:.]+")) {
			return "0.0.0.0";
		}
		return normalized;
	}
}
