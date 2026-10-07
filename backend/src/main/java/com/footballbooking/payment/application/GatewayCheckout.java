package com.footballbooking.payment.application;

public record GatewayCheckout(String url) {
	@Override
	public String toString() {
		return "GatewayCheckout[url=[REDACTED]]";
	}
}
