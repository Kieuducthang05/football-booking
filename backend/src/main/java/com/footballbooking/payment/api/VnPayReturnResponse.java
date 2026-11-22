package com.footballbooking.payment.api;

public record VnPayReturnResponse(
		boolean signatureValid,
		boolean referenceRecognized,
		String reportedResult) {
}
