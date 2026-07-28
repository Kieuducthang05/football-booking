package com.footballbooking.community.application;

import java.time.Instant;
import java.util.List;
import java.util.function.Function;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import com.footballbooking.common.api.CursorPageResponse;
import com.footballbooking.common.exception.BusinessException;
import com.footballbooking.common.pagination.CreatedAtIdCursor;
import com.footballbooking.common.pagination.CursorCodec;

@Component
public class CommunityCursorSupport {

	private static final int MAXIMUM_PAGE_SIZE = 100;

	private final CursorCodec cursorCodec;

	public CommunityCursorSupport(CursorCodec cursorCodec) {
		this.cursorCodec = cursorCodec;
	}

	public CursorPosition decode(String cursor) {
		return cursorCodec.decodeOptional(cursor)
				.map(value -> new CursorPosition(value.createdAt(), value.id()))
				.orElseGet(() -> new CursorPosition(null, null));
	}

	public int validateSize(int size) {
		if (size < 1 || size > MAXIMUM_PAGE_SIZE) {
			throw new BusinessException(
					"VALIDATION_ERROR",
					"size must be between 1 and 100",
					HttpStatus.BAD_REQUEST);
		}
		return size;
	}

	public <T, R> CursorPageResponse<R> page(
			List<T> fetched,
			int requestedSize,
			Function<T, Instant> createdAt,
			Function<T, Long> id,
			Function<List<T>, List<R>> mapper) {
		boolean hasNext = fetched.size() > requestedSize;
		List<T> selected = hasNext
				? List.copyOf(fetched.subList(0, requestedSize))
				: List.copyOf(fetched);
		List<R> content = mapper.apply(selected);
		if (!hasNext) {
			return CursorPageResponse.last(content);
		}
		T last = selected.get(selected.size() - 1);
		return CursorPageResponse.withNext(
				content,
				cursorCodec.encode(createdAt.apply(last), id.apply(last)));
	}

	public record CursorPosition(Instant createdAt, Long id) {
	}
}
