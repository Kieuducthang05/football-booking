package com.footballbooking.payment.application;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("app.payment")
public record PaymentProperties(
		String callbackSecret,
		String checkoutBaseUrl) {
}
