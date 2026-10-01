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
		URI configuredUri;
		try {
			configuredUri = URI.create(properties.checkoutBaseUrl());
		}
		catch (IllegalArgumentException exception) {
			throw new IllegalStateException("Payment checkout base URL must be a valid URI", exception);
		}
		String host = configuredUri.getHost();
		boolean https = "https".equalsIgnoreCase(configuredUri.getScheme());
		boolean localHttp = "http".equalsIgnoreCase(configuredUri.getScheme()) && isLoopbackHost(host);
		if (!configuredUri.isAbsolute()
				|| host == null
				|| configuredUri.getUserInfo() != null
				|| configuredUri.getFragment() != null
				|| (!https && !localHttp)) {
			throw new IllegalStateException(
					"Payment checkout base URL must use HTTPS; HTTP is allowed only for loopback hosts");
		}
		this.checkoutBaseUrl = properties.checkoutBaseUrl();
	}

	private boolean isLoopbackHost(String host) {
		return "localhost".equalsIgnoreCase(host)
				|| "127.0.0.1".equals(host)
				|| "::1".equals(host)
				|| "[::1]".equals(host);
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
