package com.footballbooking.common.api;

import java.util.List;

public record CursorPageResponse<T>(
		List<T> content,
		String nextCursor,
		boolean hasNext) {

	public CursorPageResponse {
		content = List.copyOf(content);
		if (!hasNext && nextCursor != null) {
			throw new IllegalArgumentException("nextCursor must be null on the last page");
		}
		if (hasNext && (nextCursor == null || nextCursor.isBlank())) {
			throw new IllegalArgumentException("nextCursor is required when another page exists");
		}
	}

	public static <T> CursorPageResponse<T> last(List<T> content) {
		return new CursorPageResponse<>(content, null, false);
	}

	public static <T> CursorPageResponse<T> withNext(List<T> content, String nextCursor) {
		return new CursorPageResponse<>(content, nextCursor, true);
	}
}
