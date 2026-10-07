package com.footballbooking.payment.infrastructure.vnpay;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("app.payment.vnpay")
public record VnPayProperties(
		String contractVersion,
		String tmnCode,
		String hashSecret,
		String paymentUrl,
		String returnUrl,
		String ipnUrl,
		String currency,
		String responseSuccessCode,
		String transactionSuccessCode,
		String orderType,
		String locale,
		Duration checkoutDuration,
		Duration rawEvidenceRetention) {

	@Override
	public String toString() {
		return "VnPayProperties[contractVersion=" + contractVersion
				+ ", merchantConfiguration=[REDACTED]]";
	}
}
