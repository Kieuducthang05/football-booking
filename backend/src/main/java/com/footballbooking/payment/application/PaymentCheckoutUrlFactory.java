package com.footballbooking.payment.application;

import java.net.URI;

import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;

import com.footballbooking.payment.domain.Payment;
import com.footballbooking.payment.domain.PaymentStatus;

@Component
class PaymentCheckoutUrlFactory {

	private final String checkoutBaseUrl;

	PaymentCheckoutUrlFactory(PaymentProperties properties) {
		if (properties.checkoutBaseUrl() == null || properties.checkoutBaseUrl().isBlank()) {
			throw new IllegalStateException("Payment checkout base URL must not be blank");
		}
		URI configuredUri = URI.create(properties.checkoutBaseUrl());
		if (!configuredUri.isAbsolute()) {
			throw new IllegalStateException("Payment checkout base URL must be absolute");
		}
		this.checkoutBaseUrl = properties.checkoutBaseUrl();
	}

	String create(Payment payment) {
		if (payment.getStatus() != PaymentStatus.PENDING || payment.getProvider() == null) {
			return null;
		}
		return UriComponentsBuilder.fromUriString(checkoutBaseUrl)
				.queryParam("provider", payment.getProvider().name())
				.queryParam("paymentReference", payment.getPaymentReference())
				.queryParam("amount", payment.getAmount().toPlainString())
				.build()
				.encode()
				.toUriString();
	}
}
