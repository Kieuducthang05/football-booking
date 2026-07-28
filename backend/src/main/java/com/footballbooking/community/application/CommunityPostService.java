package com.footballbooking.community.application;

import java.time.Clock;
import java.util.HashSet;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.footballbooking.common.exception.BusinessException;
import com.footballbooking.common.exception.ResourceNotFoundException;
import com.footballbooking.community.api.CreatePostRequest;
import com.footballbooking.community.api.PostResponse;
import com.footballbooking.community.api.UpdatePostRequest;
import com.footballbooking.community.domain.CommunityPost;
import com.footballbooking.community.domain.CommunityPostMedia;
import com.footballbooking.community.infrastructure.CommunityPostMediaRepository;
import com.footballbooking.community.infrastructure.CommunityPostRepository;
import com.footballbooking.config.security.CurrentUserProvider;
import com.footballbooking.file.application.StoredFileService;
import com.footballbooking.file.domain.StoredFilePurpose;
import com.footballbooking.user.domain.User;

@Service
public class CommunityPostService {

	private final CommunityPostRepository postRepository;
	private final CommunityPostMediaRepository mediaRepository;
	private final StoredFileService storedFileService;
	private final CommunityAccessService accessService;
	private final CommunityResponseAssembler responseAssembler;
	private final CurrentUserProvider currentUserProvider;
	private final Clock clock;

	public CommunityPostService(
			CommunityPostRepository postRepository,
			CommunityPostMediaRepository mediaRepository,
			StoredFileService storedFileService,
			CommunityAccessService accessService,
			CommunityResponseAssembler responseAssembler,
			CurrentUserProvider currentUserProvider,
			Clock clock) {
		this.postRepository = postRepository;
		this.mediaRepository = mediaRepository;
		this.storedFileService = storedFileService;
		this.accessService = accessService;
		this.responseAssembler = responseAssembler;
		this.currentUserProvider = currentUserProvider;
		this.clock = clock;
	}

	@Transactional
	public PostResponse create(CreatePostRequest request) {
		Long userId = currentUserProvider.requireUserId();
		User author = accessService.requireActiveUser(userId);
		String body = normalizeOptionalBody(request.body());
		List<Long> mediaFileIds = validateMediaIds(request.mediaFileIds());
		if (body == null && mediaFileIds.isEmpty()) {
			throw validationError("A community post must contain text or media");
		}

		CommunityPost post = postRepository.saveAndFlush(CommunityPost.create(author, body));
		if (!mediaFileIds.isEmpty()) {
			storedFileService.attachOwnedTemporaryFiles(
					userId, StoredFilePurpose.POST_MEDIA, mediaFileIds);
			for (int position = 0; position < mediaFileIds.size(); position++) {
				mediaRepository.save(CommunityPostMedia.attach(
						post, mediaFileIds.get(position), position));
			}
			mediaRepository.flush();
		}
		return responseAssembler.post(post, userId);
	}

	@Transactional(readOnly = true)
	public PostResponse get(Long postId) {
		Long userId = currentUserProvider.requireUserId();
		accessService.requireActiveUser(userId);
		return responseAssembler.post(accessService.requireVisiblePost(postId, userId), userId);
	}

	@Transactional
	public PostResponse update(Long postId, UpdatePostRequest request) {
		Long userId = currentUserProvider.requireUserId();
		accessService.requireActiveUser(userId);
		CommunityPost post = postRepository.findOwnedById(postId, userId)
				.orElseThrow(() -> new ResourceNotFoundException("Community post not found"));
		String body = normalizeOptionalBody(request.body());
		if (body == null
				&& post.getSharedPost() == null
				&& mediaRepository.countByIdPostId(postId) == 0) {
			throw validationError("A community post must contain text or media");
		}
		post.updateBody(body, clock.instant());
		postRepository.saveAndFlush(post);
		return responseAssembler.post(post, userId);
	}

	@Transactional
	public void delete(Long postId) {
		Long userId = currentUserProvider.requireUserId();
		accessService.requireActiveUser(userId);
		CommunityPost post = postRepository.findOwnedById(postId, userId)
				.orElseThrow(() -> new ResourceNotFoundException("Community post not found"));
		Long originalId = post.getSharedPost() == null ? null : post.getSharedPost().getId();
		post.delete(clock.instant());
		postRepository.saveAndFlush(post);
		if (originalId != null) {
			postRepository.decrementShareCount(originalId);
		}
	}

	private List<Long> validateMediaIds(List<Long> mediaFileIds) {
		if (mediaFileIds.size() > 10) {
			throw validationError("A community post can contain at most 10 media files");
		}
		if (new HashSet<>(mediaFileIds).size() != mediaFileIds.size()) {
			throw validationError("Media file IDs must be unique");
		}
		return List.copyOf(mediaFileIds);
	}

	private String normalizeOptionalBody(String body) {
		if (body == null || body.isBlank()) {
			return null;
		}
		String normalized = body.strip();
		if (normalized.length() > 5000) {
			throw validationError("Community post body must not exceed 5000 characters");
		}
		return normalized;
	}

	private BusinessException validationError(String message) {
		return new BusinessException("VALIDATION_ERROR", message, HttpStatus.BAD_REQUEST);
	}
}
