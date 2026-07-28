package com.footballbooking.common.pagination;

import java.time.Instant;

public record CreatedAtIdCursor(Instant createdAt, long id) {

	public CreatedAtIdCursor {
		if (createdAt == null) {
			throw new IllegalArgumentException("createdAt is required");
		}
		if (id < 1) {
			throw new IllegalArgumentException("id must be positive");
		}
	}
}
