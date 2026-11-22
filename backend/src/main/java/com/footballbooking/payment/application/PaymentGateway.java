package com.footballbooking.payment.application;

import java.time.Duration;
import java.util.Map;

import com.footballbooking.payment.domain.PaymentAttempt;
import com.footballbooking.payment.domain.PaymentProvider;

public interface PaymentGateway {

	PaymentProvider provider();

	GatewayCheckout createCheckout(PaymentAttempt attempt);

	GatewayObservation inspectObservation(Map<String, String> parameters);

	String redactRawEvidence(Map<String, String> parameters);

	String rawEvidenceHash(Map<String, String> parameters);

	String merchantAccountFingerprint();

	Duration checkoutDuration();

	Duration rawEvidenceRetention();
}
