package com.footballbooking.safety.domain;

public enum ContentReportStatus {
	PENDING,
	REVIEWING,
	RESOLVED,
	REJECTED;

	public boolean isFinal() {
		return this == RESOLVED || this == REJECTED;
	}
}
