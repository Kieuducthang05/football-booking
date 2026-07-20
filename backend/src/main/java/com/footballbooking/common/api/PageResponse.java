package com.footballbooking.common.api;

import java.util.List;

public record PageResponse<T>(
		List<T> content,
		int page,
		int size,
		long totalElements,
		int totalPages,
		boolean first,
		boolean last) {

	public static <T> PageResponse<T> of(List<T> content, int page, int size, long totalElements) {
		int totalPages = totalElements == 0
				? 0
				: (int) Math.ceil((double) totalElements / size);
		return new PageResponse<>(
				List.copyOf(content),
				page,
				size,
				totalElements,
				totalPages,
				page == 0,
				totalPages == 0 || page >= totalPages - 1);
	}
}
