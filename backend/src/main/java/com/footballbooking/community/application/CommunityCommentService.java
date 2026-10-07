package com.footballbooking.community.application;

import java.time.Clock;
import java.util.List;
import java.util.Set;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.footballbooking.common.api.CursorPageResponse;
import com.footballbooking.common.exception.ResourceNotFoundException;
import com.footballbooking.community.api.CommentPermissionsResponse;
import com.footballbooking.community.api.CommentResponse;
import com.footballbooking.community.api.CommunityAuthorResponse;
import com.footballbooking.community.api.CreateCommentRequest;
import com.footballbooking.community.api.UpdateCommentRequest;
import com.footballbooking.community.application.event.CommentRepliedEvent;
import com.footballbooking.community.application.event.PostCommentedEvent;
import com.footballbooking.community.domain.CommunityComment;
import com.footballbooking.community.domain.CommunityContentStatus;
import com.footballbooking.community.domain.CommunityPost;
import com.footballbooking.community.infrastructure.CommunityCommentRepository;
import com.footballbooking.community.infrastructure.CommunityPostRepository;
import com.footballbooking.config.security.CurrentUserProvider;
import com.footballbooking.user.domain.User;

@Service
public class CommunityCommentService {

	private static final String DELETED_PLACEHOLDER = "Bình luận đã bị xóa";

	private final CommunityCommentRepository commentRepository;
	private final CommunityPostRepository postRepository;
	private final CommunityAccessService accessService;
	private final CommunityCursorSupport cursorSupport;
	private final CurrentUserProvider currentUserProvider;
	private final ApplicationEventPublisher eventPublisher;
	private final Clock clock;

	public CommunityCommentService(
			CommunityCommentRepository commentRepository,
			CommunityPostRepository postRepository,
			CommunityAccessService accessService,
			CommunityCursorSupport cursorSupport,
			CurrentUserProvider currentUserProvider,
			ApplicationEventPublisher eventPublisher,
			Clock clock) {
		this.commentRepository = commentRepository;
		this.postRepository = postRepository;
		this.accessService = accessService;
		this.cursorSupport = cursorSupport;
		this.currentUserProvider = currentUserProvider;
		this.eventPublisher = eventPublisher;
		this.clock = clock;
	}

	@Transactional(readOnly = true)
	public CursorPageResponse<CommentResponse> comments(Long postId, String cursor, int size) {
		Long userId = currentUserProvider.requireUserId();
		accessService.requireActiveUser(userId);
		accessService.requireVisiblePost(postId, userId);
		int requestedSize = cursorSupport.validateSize(size);
		CommunityCursorSupport.CursorPosition position = cursorSupport.decode(cursor);
		boolean hasCursor = position.createdAt() != null;
		Set<Long> blocked = accessService.blockedUserIds(userId);
		PageRequest limit = PageRequest.of(0, requestedSize + 1);
		List<CommunityComment> comments = blocked.isEmpty()
				? commentRepository.findRootComments(
						postId, hasCursor, position.createdAt(), position.id(), limit)
				: commentRepository.findRootCommentsExcludingAuthors(
						postId, blocked, hasCursor, position.createdAt(), position.id(), limit);
		return cursorSupport.page(
				comments,
				requestedSize,
				CommunityComment::getCreatedAt,
				CommunityComment::getId,
				selected -> selected.stream().map(item -> response(item, userId)).toList());
	}

	@Transactional(readOnly = true)
	public CursorPageResponse<CommentResponse> replies(
			Long parentCommentId,
			String cursor,
			int size) {
		Long userId = currentUserProvider.requireUserId();
		accessService.requireActiveUser(userId);
		CommunityComment parent = requireActiveRoot(parentCommentId);
		accessService.requireVisiblePost(parent.getPost().getId(), userId);
		Set<Long> blocked = accessService.blockedUserIds(userId);
		if (blocked.contains(parent.getAuthor().getId())) {
			throw new ResourceNotFoundException("Community comment not found");
		}
		int requestedSize = cursorSupport.validateSize(size);
		CommunityCursorSupport.CursorPosition position = cursorSupport.decode(cursor);
		boolean hasCursor = position.createdAt() != null;
		PageRequest limit = PageRequest.of(0, requestedSize + 1);
		List<CommunityComment> replies = blocked.isEmpty()
				? commentRepository.findReplies(
						parentCommentId, hasCursor, position.createdAt(), position.id(), limit)
				: commentRepository.findRepliesExcludingAuthors(
						parentCommentId, blocked, hasCursor, position.createdAt(), position.id(), limit);
		return cursorSupport.page(
				replies,
				requestedSize,
				CommunityComment::getCreatedAt,
				CommunityComment::getId,
				selected -> selected.stream().map(item -> response(item, userId)).toList());
	}

	@Transactional
	public CommentResponse create(Long postId, CreateCommentRequest request) {
		Long userId = currentUserProvider.requireUserId();
		User actor = accessService.requireActiveUser(userId);
		CommunityPost post = accessService.requireVisiblePost(postId, userId);
		CommunityComment comment = commentRepository.saveAndFlush(
				CommunityComment.create(post, actor, normalizeBody(request.body())));
		if (postRepository.incrementCommentCount(postId) != 1) {
			throw new ResourceNotFoundException("Community post not found");
		}
		if (!userId.equals(post.getAuthor().getId())) {
			eventPublisher.publishEvent(new PostCommentedEvent(
					userId,
					actor.getFullName(),
					post.getAuthor().getId(),
					postId,
					comment.getId()));
		}
		return response(comment, userId);
	}

	@Transactional
	public CommentResponse reply(Long parentCommentId, CreateCommentRequest request) {
		Long userId = currentUserProvider.requireUserId();
		User actor = accessService.requireActiveUser(userId);
		CommunityComment parent = requireActiveRoot(parentCommentId);
		CommunityPost post = accessService.requireVisiblePost(parent.getPost().getId(), userId);
		accessService.requireUsersCanInteract(userId, parent.getAuthor().getId());
		CommunityComment reply = commentRepository.saveAndFlush(
				CommunityComment.reply(post, actor, parent, normalizeBody(request.body())));
		if (commentRepository.incrementReplyCount(parentCommentId) != 1
				|| postRepository.incrementCommentCount(post.getId()) != 1) {
			throw new ResourceNotFoundException("Community comment not found");
		}
		if (!userId.equals(parent.getAuthor().getId())) {
			eventPublisher.publishEvent(new CommentRepliedEvent(
					userId,
					actor.getFullName(),
					parent.getAuthor().getId(),
					post.getId(),
					reply.getId()));
		}
		return response(reply, userId);
	}

	@Transactional
	public CommentResponse update(Long commentId, UpdateCommentRequest request) {
		Long userId = currentUserProvider.requireUserId();
		accessService.requireActiveUser(userId);
		CommunityComment comment = commentRepository.findOwnedById(commentId, userId)
				.orElseThrow(() -> new ResourceNotFoundException("Community comment not found"));
		comment.updateBody(normalizeBody(request.body()), clock.instant());
		return response(commentRepository.saveAndFlush(comment), userId);
	}

	@Transactional
	public void delete(Long commentId) {
		Long userId = currentUserProvider.requireUserId();
		accessService.requireActiveUser(userId);
		CommunityComment comment = commentRepository.findOwnedById(commentId, userId)
				.orElseThrow(() -> new ResourceNotFoundException("Community comment not found"));
		boolean counted = comment.getStatus() == CommunityContentStatus.ACTIVE;
		Long parentId = comment.getParentComment() == null
				? null
				: comment.getParentComment().getId();
		Long postId = comment.getPost().getId();
		comment.delete(clock.instant());
		commentRepository.saveAndFlush(comment);
		if (counted) {
			postRepository.decrementCommentCount(postId);
			if (parentId != null) {
				commentRepository.decrementReplyCount(parentId);
			}
		}
	}

	private CommunityComment requireActiveRoot(Long commentId) {
		CommunityComment comment = commentRepository.findActiveById(commentId)
				.orElseThrow(() -> new ResourceNotFoundException("Community comment not found"));
		if (comment.isReply()) {
			throw new ResourceNotFoundException("Community comment not found");
		}
		return comment;
	}

	private String normalizeBody(String body) {
		return body.strip();
	}

	private CommentResponse response(CommunityComment comment, Long currentUserId) {
		boolean active = comment.getStatus() == CommunityContentStatus.ACTIVE;
		boolean owned = active && comment.getAuthor().getId().equals(currentUserId);
		return new CommentResponse(
				comment.getId(),
				comment.getPost().getId(),
				comment.getParentComment() == null ? null : comment.getParentComment().getId(),
				CommunityAuthorResponse.from(comment.getAuthor()),
				active ? comment.getBody() : DELETED_PLACEHOLDER,
				comment.getStatus(),
				comment.getReplyCount(),
				comment.getCreatedAt(),
				comment.getEditedAt(),
				new CommentPermissionsResponse(
						owned,
						owned,
						active && !comment.getAuthor().getId().equals(currentUserId)));
	}
}
