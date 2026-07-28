package com.footballbooking.community.application;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.footballbooking.common.exception.BusinessException;
import com.footballbooking.common.exception.ResourceNotFoundException;
import com.footballbooking.community.api.CreateShareRequest;
import com.footballbooking.community.api.PostResponse;
import com.footballbooking.community.application.event.PostSharedEvent;
import com.footballbooking.community.domain.CommunityContentStatus;
import com.footballbooking.community.domain.CommunityPost;
import com.footballbooking.community.infrastructure.CommunityPostRepository;
import com.footballbooking.config.security.CurrentUserProvider;
import com.footballbooking.user.domain.User;

@Service
public class CommunityShareService {

	private final CommunityPostRepository postRepository;
	private final CommunityAccessService accessService;
	private final CommunityResponseAssembler responseAssembler;
	private final CurrentUserProvider currentUserProvider;
	private final ApplicationEventPublisher eventPublisher;

	public CommunityShareService(
			CommunityPostRepository postRepository,
			CommunityAccessService accessService,
			CommunityResponseAssembler responseAssembler,
			CurrentUserProvider currentUserProvider,
			ApplicationEventPublisher eventPublisher) {
		this.postRepository = postRepository;
		this.accessService = accessService;
		this.responseAssembler = responseAssembler;
		this.currentUserProvider = currentUserProvider;
		this.eventPublisher = eventPublisher;
	}

	@Transactional
	public PostResponse share(Long sourcePostId, CreateShareRequest request) {
		Long userId = currentUserProvider.requireUserId();
		User actor = accessService.requireActiveUser(userId);
		CommunityPost source = accessService.requireVisiblePost(sourcePostId, userId);
		CommunityPost original = source.getSharedPost() == null ? source : source.getSharedPost();
		if (original.getStatus() != CommunityContentStatus.ACTIVE) {
			throw new ResourceNotFoundException("Community post not found");
		}
		accessService.requireUsersCanInteract(userId, original.getAuthor().getId());

		String body = normalizeOptionalBody(request.body());
		CommunityPost shared = postRepository.saveAndFlush(
				CommunityPost.share(actor, body, original));
		if (postRepository.incrementShareCount(original.getId()) != 1) {
			throw new ResourceNotFoundException("Community post not found");
		}
		if (!userId.equals(original.getAuthor().getId())) {
			eventPublisher.publishEvent(new PostSharedEvent(
					userId,
					actor.getFullName(),
					original.getAuthor().getId(),
					original.getId(),
					shared.getId()));
		}
		CommunityPost responsePost = postRepository.findActiveById(shared.getId())
				.orElseThrow(() -> new ResourceNotFoundException("Community post not found"));
		return responseAssembler.post(responsePost, userId);
	}

	private String normalizeOptionalBody(String body) {
		if (body == null || body.isBlank()) {
			return null;
		}
		String normalized = body.strip();
		if (normalized.length() > 5000) {
			throw new BusinessException(
					"VALIDATION_ERROR",
					"Community post body must not exceed 5000 characters",
					HttpStatus.BAD_REQUEST);
		}
		return normalized;
	}
}
