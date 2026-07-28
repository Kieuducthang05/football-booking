package com.footballbooking.community.application;

import java.util.Set;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.footballbooking.common.exception.ResourceNotFoundException;
import com.footballbooking.community.domain.CommunityPost;
import com.footballbooking.community.infrastructure.CommunityPostRepository;
import com.footballbooking.safety.application.UserBlockService;
import com.footballbooking.user.domain.User;
import com.footballbooking.user.infrastructure.UserRepository;

@Component
public class CommunityAccessService {

	private final CommunityPostRepository postRepository;
	private final UserRepository userRepository;
	private final UserBlockService userBlockService;

	public CommunityAccessService(
			CommunityPostRepository postRepository,
			UserRepository userRepository,
			UserBlockService userBlockService) {
		this.postRepository = postRepository;
		this.userRepository = userRepository;
		this.userBlockService = userBlockService;
	}

	@Transactional(readOnly = true)
	public User requireActiveUser(Long userId) {
		return userRepository.findById(userId)
				.filter(User::isActive)
				.orElseThrow(() -> new ResourceNotFoundException("User not found"));
	}

	@Transactional(readOnly = true)
	public CommunityPost requireVisiblePost(Long postId, Long viewerId) {
		CommunityPost post = postRepository.findActiveById(postId)
				.orElseThrow(() -> new ResourceNotFoundException("Community post not found"));
		if (userBlockService.isBlockedEitherDirection(viewerId, post.getAuthor().getId())) {
			throw new ResourceNotFoundException("Community post not found");
		}
		return post;
	}

	@Transactional(readOnly = true)
	public Set<Long> blockedUserIds(Long userId) {
		return Set.copyOf(userBlockService.findBlockedUserIdsInEitherDirection(userId));
	}

	public void requireUsersCanInteract(Long firstUserId, Long secondUserId) {
		userBlockService.requireNotBlocked(firstUserId, secondUserId);
	}
}
