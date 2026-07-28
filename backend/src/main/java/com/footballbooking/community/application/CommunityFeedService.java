package com.footballbooking.community.application;

import java.util.List;
import java.util.Set;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.footballbooking.common.api.CursorPageResponse;
import com.footballbooking.community.api.PostResponse;
import com.footballbooking.community.domain.CommunityPost;
import com.footballbooking.community.infrastructure.CommunityPostRepository;
import com.footballbooking.config.security.CurrentUserProvider;

@Service
public class CommunityFeedService {

	private final CommunityPostRepository postRepository;
	private final CommunityAccessService accessService;
	private final CommunityResponseAssembler responseAssembler;
	private final CommunityCursorSupport cursorSupport;
	private final CurrentUserProvider currentUserProvider;

	public CommunityFeedService(
			CommunityPostRepository postRepository,
			CommunityAccessService accessService,
			CommunityResponseAssembler responseAssembler,
			CommunityCursorSupport cursorSupport,
			CurrentUserProvider currentUserProvider) {
		this.postRepository = postRepository;
		this.accessService = accessService;
		this.responseAssembler = responseAssembler;
		this.cursorSupport = cursorSupport;
		this.currentUserProvider = currentUserProvider;
	}

	@Transactional(readOnly = true)
	public CursorPageResponse<PostResponse> feed(String cursor, int size) {
		Long userId = currentUserProvider.requireUserId();
		accessService.requireActiveUser(userId);
		int requestedSize = cursorSupport.validateSize(size);
		CommunityCursorSupport.CursorPosition position = cursorSupport.decode(cursor);
		boolean hasCursor = position.createdAt() != null;
		Set<Long> blockedUserIds = accessService.blockedUserIds(userId);
		PageRequest limit = PageRequest.of(0, requestedSize + 1);
		List<CommunityPost> posts = blockedUserIds.isEmpty()
				? postRepository.findFeed(
						hasCursor, position.createdAt(), position.id(), limit)
				: postRepository.findFeedExcludingAuthors(
						blockedUserIds, hasCursor, position.createdAt(), position.id(), limit);
		return cursorSupport.page(
				posts,
				requestedSize,
				CommunityPost::getCreatedAt,
				CommunityPost::getId,
				selected -> responseAssembler.posts(selected, userId));
	}

	@Transactional(readOnly = true)
	public CursorPageResponse<PostResponse> userPosts(Long authorId, String cursor, int size) {
		Long userId = currentUserProvider.requireUserId();
		accessService.requireActiveUser(userId);
		accessService.requireActiveUser(authorId);
		if (!userId.equals(authorId)) {
			accessService.requireUsersCanInteract(userId, authorId);
		}
		int requestedSize = cursorSupport.validateSize(size);
		CommunityCursorSupport.CursorPosition position = cursorSupport.decode(cursor);
		List<CommunityPost> posts = postRepository.findActiveByAuthor(
				authorId,
				position.createdAt() != null,
				position.createdAt(),
				position.id(),
				PageRequest.of(0, requestedSize + 1));
		return cursorSupport.page(
				posts,
				requestedSize,
				CommunityPost::getCreatedAt,
				CommunityPost::getId,
				selected -> responseAssembler.posts(selected, userId));
	}
}
