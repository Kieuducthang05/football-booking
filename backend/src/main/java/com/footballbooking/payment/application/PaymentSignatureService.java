package com.footballbooking.payment.application;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.HexFormat;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.stereotype.Component;

import com.footballbooking.payment.api.PaymentCallbackRequest;
import com.footballbooking.payment.domain.PaymentProvider;

@Component
public class PaymentSignatureService {

	private static final String HMAC_ALGORITHM = "HmacSHA256";

	private final byte[] secret;

	public PaymentSignatureService(PaymentProperties properties) {
		if (properties.callbackSecret() == null
				|| properties.callbackSecret().getBytes(StandardCharsets.UTF_8).length < 32) {
			throw new IllegalStateException(
					"Payment callback secret must contain at least 32 UTF-8 bytes");
		}
		this.secret = properties.callbackSecret().getBytes(StandardCharsets.UTF_8).clone();
	}

	public String sign(PaymentProvider provider, PaymentCallbackRequest request) {
		try {
			Mac mac = Mac.getInstance(HMAC_ALGORITHM);
			mac.init(new SecretKeySpec(secret, HMAC_ALGORITHM));
			return HexFormat.of().formatHex(mac.doFinal(
					canonicalPayload(provider, request).getBytes(StandardCharsets.UTF_8)));
		}
		catch (GeneralSecurityException exception) {
			throw new IllegalStateException("HMAC-SHA256 is not available", exception);
		}
	}

	public boolean verify(
			PaymentProvider provider,
			PaymentCallbackRequest request,
			String suppliedSignature) {
		if (suppliedSignature == null || suppliedSignature.isBlank()) {
			return false;
		}
		String candidate = suppliedSignature.trim();
		if (candidate.regionMatches(true, 0, "sha256=", 0, "sha256=".length())) {
			candidate = candidate.substring("sha256=".length());
		}
		try {
			byte[] supplied = HexFormat.of().parseHex(candidate);
			byte[] expected = HexFormat.of().parseHex(sign(provider, request));
			return MessageDigest.isEqual(expected, supplied);
		}
		catch (IllegalArgumentException exception) {
			return false;
		}
	}

	private String canonicalPayload(
			PaymentProvider provider,
			PaymentCallbackRequest request) {
		return String.join(
				"\n",
				provider.name(),
				request.paymentReference(),
				request.providerTransactionId(),
				canonicalAmount(request.amount()),
				request.status().name(),
				request.timestamp().toString(),
				request.failureReason() == null ? "" : request.failureReason());
	}

	private String canonicalAmount(BigDecimal amount) {
		BigDecimal normalized = amount.stripTrailingZeros();
		if (normalized.scale() < 0) {
			normalized = normalized.setScale(0);
		}
		return normalized.toPlainString();
	}
}
