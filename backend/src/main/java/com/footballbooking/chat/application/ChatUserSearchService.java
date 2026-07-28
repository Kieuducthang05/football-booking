package com.footballbooking.chat.application;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.footballbooking.chat.api.ChatUserSearchResponse;
import com.footballbooking.chat.infrastructure.ChatUserSearchRepository;
import com.footballbooking.common.api.PageResponse;
import com.footballbooking.common.exception.BusinessException;
import com.footballbooking.common.ratelimit.ActivityRateLimitAction;
import com.footballbooking.common.ratelimit.ActivityRateLimitService;
import com.footballbooking.config.security.CurrentUserProvider;
import com.footballbooking.user.domain.User;

@Service
public class ChatUserSearchService {

	private static final int MAXIMUM_PAGE_SIZE = 100;

	private final ChatUserSearchRepository searchRepository;
	private final CurrentUserProvider currentUserProvider;
	private final ChatAccessService accessService;
	private final ActivityRateLimitService rateLimitService;

	public ChatUserSearchService(
			ChatUserSearchRepository searchRepository,
			CurrentUserProvider currentUserProvider,
			ChatAccessService accessService,
			ActivityRateLimitService rateLimitService) {
		this.searchRepository = searchRepository;
		this.currentUserProvider = currentUserProvider;
		this.accessService = accessService;
		this.rateLimitService = rateLimitService;
	}

	@Transactional(readOnly = true)
	public PageResponse<ChatUserSearchResponse> search(String query, int page, int size) {
		validatePage(page, size);
		String normalized = query == null ? "" : query.strip();
		if (normalized.length() < 2 || normalized.length() > 100) {
			throw validationError("query must contain between 2 and 100 characters");
		}
		Long userId = currentUserProvider.requireUserId();
		accessService.requireActiveUser(userId);
		rateLimitService.check(ActivityRateLimitAction.USER_SEARCH, userId);
		Page<User> result = searchRepository.searchAvailableUsers(
				userId,
				normalized,
				PageRequest.of(page, size));
		return PageResponse.of(
				result.getContent().stream()
						.map(ChatUserSearchResponse::from)
						.toList(),
				page,
				size,
				result.getTotalElements());
	}

	private void validatePage(int page, int size) {
		if (page < 0 || size < 1 || size > MAXIMUM_PAGE_SIZE
				|| page > Integer.MAX_VALUE / size) {
			throw validationError(
					"page must be non-negative and size must be between 1 and 100");
		}
	}

	private BusinessException validationError(String message) {
		return new BusinessException("VALIDATION_ERROR", message, HttpStatus.BAD_REQUEST);
	}
}
