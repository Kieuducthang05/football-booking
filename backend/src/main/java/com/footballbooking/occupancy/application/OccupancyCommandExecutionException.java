package com.footballbooking.occupancy.application;

import java.util.Objects;

public class OccupancyCommandExecutionException extends RuntimeException {

	private final OccupancyFailureKind kind;

	public OccupancyCommandExecutionException(
			OccupancyFailureKind kind,
			String message) {
		super(message);
		this.kind = Objects.requireNonNull(kind, "kind");
	}

	public OccupancyCommandExecutionException(
			OccupancyFailureKind kind,
			String message,
			Throwable cause) {
		super(message, cause);
		this.kind = Objects.requireNonNull(kind, "kind");
	}

	public OccupancyFailureKind getKind() {
		return kind;
	}
}
