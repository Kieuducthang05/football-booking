package com.footballbooking.community.application;

import java.util.EnumMap;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.footballbooking.common.exception.ResourceNotFoundException;
import com.footballbooking.community.api.ReactionResponse;
import com.footballbooking.community.api.ReactionSummaryResponse;
import com.footballbooking.community.api.SetReactionRequest;
import com.footballbooking.community.domain.CommunityPost;
import com.footballbooking.community.domain.PostReactionType;
import com.footballbooking.community.infrastructure.CommunityPostRepository;
import com.footballbooking.community.infrastructure.PostReactionRepository;
import com.footballbooking.config.security.CurrentUserProvider;
import com.footballbooking.user.domain.User;

@Service
public class CommunityReactionService {

	private final PostReactionRepository reactionRepository;
	private final CommunityPostRepository postRepository;
	private final CommunityAccessService accessService;
	private final CurrentUserProvider currentUserProvider;

	public CommunityReactionService(
			PostReactionRepository reactionRepository,
			CommunityPostRepository postRepository,
			CommunityAccessService accessService,
			CurrentUserProvider currentUserProvider) {
		this.reactionRepository = reactionRepository;
		this.postRepository = postRepository;
		this.accessService = accessService;
		this.currentUserProvider = currentUserProvider;
	}

	@Transactional
	public ReactionResponse set(Long postId, SetReactionRequest request) {
		Long userId = currentUserProvider.requireUserId();
		accessService.requireActiveUser(userId);
		accessService.requireVisiblePost(postId, userId);

		int inserted = reactionRepository.insertIfAbsent(
				postId, userId, request.type().name());
		int changed;
		if (inserted == 1) {
			if (postRepository.incrementReactionCount(postId) != 1) {
				throw new ResourceNotFoundException("Community post not found");
			}
			changed = 1;
		}
		else {
			changed = reactionRepository.updateTypeIfDifferent(postId, userId, request.type());
		}

		return new ReactionResponse(request.type(), summarize(postId));
	}

	@Transactional
	public ReactionResponse remove(Long postId) {
		Long userId = currentUserProvider.requireUserId();
		accessService.requireActiveUser(userId);
		accessService.requireVisiblePost(postId, userId);
		if (reactionRepository.deleteOwned(postId, userId) == 1) {
			postRepository.decrementReactionCount(postId);
		}
		return new ReactionResponse(null, summarize(postId));
	}

	private ReactionSummaryResponse summarize(Long postId) {
		Map<PostReactionType, Long> counts = new EnumMap<>(PostReactionType.class);
		for (PostReactionRepository.ReactionCountView row
				: reactionRepository.summarize(java.util.List.of(postId))) {
			counts.put(row.getType(), row.getCount());
		}
		return new ReactionSummaryResponse(counts);
	}
}
