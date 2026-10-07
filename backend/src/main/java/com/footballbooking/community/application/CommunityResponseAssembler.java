package com.footballbooking.community.application;

import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.footballbooking.community.api.CommunityAuthorResponse;
import com.footballbooking.community.api.CommunityMediaResponse;
import com.footballbooking.community.api.PostPermissionsResponse;
import com.footballbooking.community.api.PostResponse;
import com.footballbooking.community.api.ReactionSummaryResponse;
import com.footballbooking.community.api.SharedPostResponse;
import com.footballbooking.community.domain.CommunityContentStatus;
import com.footballbooking.community.domain.CommunityPost;
import com.footballbooking.community.domain.CommunityPostMedia;
import com.footballbooking.community.domain.PostReactionType;
import com.footballbooking.community.infrastructure.CommunityPostMediaRepository;
import com.footballbooking.community.infrastructure.PostReactionRepository;
import com.footballbooking.file.application.StoredFileDescriptor;
import com.footballbooking.file.application.StoredFileService;
import com.footballbooking.safety.application.UserBlockService;

@Component
public class CommunityResponseAssembler {

	private final CommunityPostMediaRepository mediaRepository;
	private final PostReactionRepository reactionRepository;
	private final StoredFileService storedFileService;
	private final UserBlockService userBlockService;

	public CommunityResponseAssembler(
			CommunityPostMediaRepository mediaRepository,
			PostReactionRepository reactionRepository,
			StoredFileService storedFileService,
			UserBlockService userBlockService) {
		this.mediaRepository = mediaRepository;
		this.reactionRepository = reactionRepository;
		this.storedFileService = storedFileService;
		this.userBlockService = userBlockService;
	}

	@Transactional(readOnly = true)
	public List<PostResponse> posts(List<CommunityPost> posts, Long currentUserId) {
		if (posts.isEmpty()) {
			return List.of();
		}
		// Recheck on every response: an author can be blocked after a share was created.
		Set<Long> blockedUserIds = userBlockService.findBlockedUserIdsInEitherDirection(currentUserId);
		Set<Long> responsePostIds = new LinkedHashSet<>();
		Set<Long> mediaPostIds = new LinkedHashSet<>();
		for (CommunityPost post : posts) {
			responsePostIds.add(post.getId());
			mediaPostIds.add(post.getId());
			if (isSharedPostAvailable(post.getSharedPost(), blockedUserIds)) {
				mediaPostIds.add(post.getSharedPost().getId());
			}
		}

		Map<Long, List<CommunityMediaResponse>> mediaByPost = loadMedia(mediaPostIds);
		Map<Long, Map<PostReactionType, Long>> summaries = loadSummaries(responsePostIds);
		Map<Long, PostReactionType> myReactions = loadMyReactions(responsePostIds, currentUserId);

		return posts.stream()
				.map(post -> toPost(
						post,
						currentUserId,
						blockedUserIds,
						mediaByPost,
						summaries.getOrDefault(post.getId(), Map.of()),
						myReactions.get(post.getId())))
				.toList();
	}

	public PostResponse post(CommunityPost post, Long currentUserId) {
		return posts(List.of(post), currentUserId).getFirst();
	}

	private Map<Long, List<CommunityMediaResponse>> loadMedia(Collection<Long> postIds) {
		List<CommunityPostMedia> media = mediaRepository.findAllByPostIds(postIds);
		if (media.isEmpty()) {
			return Map.of();
		}
		List<Long> fileIds = media.stream().map(CommunityPostMedia::getFileId).toList();
		Map<Long, StoredFileDescriptor> descriptors = new HashMap<>();
		for (StoredFileDescriptor descriptor : storedFileService.findDescriptors(fileIds)) {
			descriptors.put(descriptor.id(), descriptor);
		}
		Map<Long, List<CommunityMediaResponse>> result = new HashMap<>();
		for (CommunityPostMedia item : media) {
			StoredFileDescriptor file = descriptors.get(item.getFileId());
			if (file == null) {
				continue;
			}
			result.computeIfAbsent(item.getPostId(), ignored -> new ArrayList<>())
					.add(new CommunityMediaResponse(
							file.id(),
							file.originalFileName(),
							file.contentType(),
							file.fileSize(),
							"/api/files/" + file.id() + "/content",
							item.getPosition()));
		}
		result.replaceAll((ignored, value) -> List.copyOf(value));
		return Map.copyOf(result);
	}

	private Map<Long, Map<PostReactionType, Long>> loadSummaries(Collection<Long> postIds) {
		Map<Long, Map<PostReactionType, Long>> result = new HashMap<>();
		for (PostReactionRepository.ReactionCountView row : reactionRepository.summarize(postIds)) {
			result.computeIfAbsent(row.getPostId(), ignored -> new EnumMap<>(PostReactionType.class))
					.put(row.getType(), row.getCount());
		}
		return result;
	}

	private Map<Long, PostReactionType> loadMyReactions(
			Collection<Long> postIds,
			Long currentUserId) {
		Map<Long, PostReactionType> result = new HashMap<>();
		for (PostReactionRepository.MyReactionView row
				: reactionRepository.findMine(postIds, currentUserId)) {
			result.put(row.getPostId(), row.getType());
		}
		return result;
	}

	private PostResponse toPost(
			CommunityPost post,
			Long currentUserId,
			Set<Long> blockedUserIds,
			Map<Long, List<CommunityMediaResponse>> mediaByPost,
			Map<PostReactionType, Long> summary,
			PostReactionType myReaction) {
		boolean owned = post.getAuthor().getId().equals(currentUserId);
		return new PostResponse(
				post.getId(),
				CommunityAuthorResponse.from(post.getAuthor()),
				post.getBody(),
				mediaByPost.getOrDefault(post.getId(), List.of()),
				post.getVisibility(),
				post.getStatus(),
				post.getCreatedAt(),
				post.getEditedAt(),
				new ReactionSummaryResponse(summary),
				myReaction,
				post.getCommentCount(),
				post.getShareCount(),
				toSharedPost(post.getSharedPost(), mediaByPost, blockedUserIds),
				new PostPermissionsResponse(owned, owned, !owned));
	}

	private SharedPostResponse toSharedPost(
			CommunityPost sharedPost,
			Map<Long, List<CommunityMediaResponse>> mediaByPost,
			Set<Long> blockedUserIds) {
		if (sharedPost == null) {
			return null;
		}
		if (!isSharedPostAvailable(sharedPost, blockedUserIds)) {
			// Preserve the reference, but do not expose author or moderation metadata.
			return new SharedPostResponse(sharedPost.getId(), null, null, List.of(), null, null, false);
		}
		return new SharedPostResponse(
				sharedPost.getId(),
				CommunityAuthorResponse.from(sharedPost.getAuthor()),
				sharedPost.getBody(),
				mediaByPost.getOrDefault(sharedPost.getId(), List.of()),
				sharedPost.getStatus(),
				sharedPost.getCreatedAt(),
				true);
	}

	private boolean isSharedPostAvailable(CommunityPost post, Set<Long> blockedUserIds) {
		return post != null
				&& post.getStatus() == CommunityContentStatus.ACTIVE
				&& !blockedUserIds.contains(post.getAuthor().getId());
	}
}
