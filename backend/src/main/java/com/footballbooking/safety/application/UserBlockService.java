package com.footballbooking.safety.application;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.footballbooking.common.api.PageResponse;
import com.footballbooking.common.exception.BusinessException;
import com.footballbooking.common.exception.ResourceNotFoundException;
import com.footballbooking.config.security.CurrentUserProvider;
import com.footballbooking.safety.api.BlockedUserResponse;
import com.footballbooking.safety.application.event.UserBlockChangedEvent;
import com.footballbooking.safety.domain.UserBlock;
import com.footballbooking.safety.domain.UserBlockId;
import com.footballbooking.safety.infrastructure.UserBlockRepository;
import com.footballbooking.user.domain.User;
import com.footballbooking.user.infrastructure.UserRepository;

@Service
public class UserBlockService {

	private static final int MAXIMUM_PAGE_SIZE = 100;

	private final UserBlockRepository userBlockRepository;
	private final UserRepository userRepository;
	private final CurrentUserProvider currentUserProvider;
	private final ApplicationEventPublisher eventPublisher;

	public UserBlockService(
			UserBlockRepository userBlockRepository,
			UserRepository userRepository,
			CurrentUserProvider currentUserProvider,
			ApplicationEventPublisher eventPublisher) {
		this.userBlockRepository = userBlockRepository;
		this.userRepository = userRepository;
		this.currentUserProvider = currentUserProvider;
		this.eventPublisher = eventPublisher;
	}

	@Transactional
	public BlockedUserResponse block(Long blockedUserId) {
		Long blockerId = currentUserProvider.requireUserId();
		userRepository.findById(blockerId)
				.filter(User::isActive)
				.orElseThrow(() -> new BusinessException(
						"USER_BLOCK_NOT_ALLOWED",
						"Only active users can block another user",
						HttpStatus.FORBIDDEN));
		if (blockerId.equals(blockedUserId)) {
			throw new BusinessException(
					"SELF_BLOCK_NOT_ALLOWED",
					"You cannot block your own account",
					HttpStatus.BAD_REQUEST);
		}
		User blockedUser = userRepository.findById(blockedUserId)
				.filter(User::isActive)
				.orElseThrow(() -> new ResourceNotFoundException("User not found"));
		int inserted = userBlockRepository.insertIfAbsent(blockerId, blockedUserId);
		UserBlock block = userBlockRepository.findById(new UserBlockId(blockerId, blockedUserId))
				.orElseThrow(() -> new IllegalStateException("User block was not persisted"));
		if (inserted > 0) {
			eventPublisher.publishEvent(new UserBlockChangedEvent(
					blockerId,
					blockedUserId,
					true));
		}
		return toResponse(block, blockedUser);
	}

	@Transactional
	public void unblock(Long blockedUserId) {
		Long blockerId = currentUserProvider.requireUserId();
		int deleted = userBlockRepository.deleteByUsers(
				blockerId,
				blockedUserId);
		if (deleted > 0) {
			eventPublisher.publishEvent(new UserBlockChangedEvent(
					blockerId,
					blockedUserId,
					false));
		}
	}

	@Transactional(readOnly = true)
	public PageResponse<BlockedUserResponse> listBlocked(int page, int size) {
		validatePage(page, size);
		Long blockerId = currentUserProvider.requireUserId();
		Page<UserBlock> result = userBlockRepository.findAllBlockedBy(
				blockerId,
				PageRequest.of(
						page,
						size,
						Sort.by(Sort.Order.desc("createdAt"))));
		Set<Long> blockedIds = new LinkedHashSet<>();
		for (UserBlock block : result.getContent()) {
			blockedIds.add(block.getId().getBlockedId());
		}
		Map<Long, User> usersById = new HashMap<>();
		for (User user : userRepository.findAllById(blockedIds)) {
			usersById.put(user.getId(), user);
		}
		List<BlockedUserResponse> content = result.getContent().stream()
				.map(block -> {
					User user = usersById.get(block.getId().getBlockedId());
					if (user == null) {
						throw new IllegalStateException("Blocked user no longer exists");
					}
					return toResponse(block, user);
				})
				.toList();
		return PageResponse.of(content, page, size, result.getTotalElements());
	}

	@Transactional(readOnly = true)
	public boolean hasBlocked(Long blockerId, Long blockedId) {
		return userBlockRepository.existsById(new UserBlockId(blockerId, blockedId));
	}

	@Transactional(readOnly = true)
	public boolean isBlockedEitherDirection(Long firstUserId, Long secondUserId) {
		if (firstUserId == null || secondUserId == null || firstUserId.equals(secondUserId)) {
			return false;
		}
		return userBlockRepository.existsInEitherDirection(firstUserId, secondUserId);
	}

	@Transactional(readOnly = true)
	public Set<Long> findBlockedUserIdsInEitherDirection(Long userId) {
		return Set.copyOf(userBlockRepository.findBlockedUserIdsInEitherDirection(userId));
	}

	@Transactional(readOnly = true)
	public void requireNotBlocked(Long firstUserId, Long secondUserId) {
		if (isBlockedEitherDirection(firstUserId, secondUserId)) {
			throw new BusinessException(
					"USER_INTERACTION_BLOCKED",
					"Interaction is unavailable because one user has blocked the other",
					HttpStatus.FORBIDDEN);
		}
	}

	private BlockedUserResponse toResponse(UserBlock block, User user) {
		return new BlockedUserResponse(
				user.getId(),
				user.getFullName(),
				user.getAvatarUrl(),
				user.getRole(),
				block.getCreatedAt());
	}

	private void validatePage(int page, int size) {
		if (page < 0) {
			throw validationError("page must be greater than or equal to zero");
		}
		if (size < 1 || size > MAXIMUM_PAGE_SIZE) {
			throw validationError("size must be between 1 and 100");
		}
		if (page > Integer.MAX_VALUE / size) {
			throw validationError("page is too large");
		}
	}

	private BusinessException validationError(String message) {
		return new BusinessException("VALIDATION_ERROR", message, HttpStatus.BAD_REQUEST);
	}
}
