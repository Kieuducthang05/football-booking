package com.footballbooking.community.application;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.footballbooking.admin.application.AdminAuditService;
import com.footballbooking.common.exception.BusinessException;
import com.footballbooking.common.exception.ResourceNotFoundException;
import com.footballbooking.community.api.CommunityModerationResponse;
import com.footballbooking.community.api.ModerateCommunityContentRequest;
import com.footballbooking.community.application.event.CommunityContentModeratedEvent;
import com.footballbooking.community.domain.CommunityComment;
import com.footballbooking.community.domain.CommunityContentStatus;
import com.footballbooking.community.domain.CommunityPost;
import com.footballbooking.community.infrastructure.CommunityCommentRepository;
import com.footballbooking.community.infrastructure.CommunityPostRepository;
import com.footballbooking.config.security.CurrentUserProvider;
import com.footballbooking.user.domain.User;
import com.footballbooking.user.domain.UserRole;

@Service
public class CommunityModerationService {

	private final CommunityPostRepository postRepository;
	private final CommunityCommentRepository commentRepository;
	private final CommunityAccessService accessService;
	private final AdminAuditService adminAuditService;
	private final CurrentUserProvider currentUserProvider;
	private final ApplicationEventPublisher eventPublisher;

	public CommunityModerationService(
			CommunityPostRepository postRepository,
			CommunityCommentRepository commentRepository,
			CommunityAccessService accessService,
			AdminAuditService adminAuditService,
			CurrentUserProvider currentUserProvider,
			ApplicationEventPublisher eventPublisher) {
		this.postRepository = postRepository;
		this.commentRepository = commentRepository;
		this.accessService = accessService;
		this.adminAuditService = adminAuditService;
		this.currentUserProvider = currentUserProvider;
		this.eventPublisher = eventPublisher;
	}

	@Transactional
	public CommunityModerationResponse hidePost(
			Long postId,
			ModerateCommunityContentRequest request) {
		Long adminId = requireAdmin();
		CommunityPost post = postRepository.findByIdForModeration(postId)
				.orElseThrow(() -> new ResourceNotFoundException("Community post not found"));
		requireStatus(post.getStatus(), CommunityContentStatus.ACTIVE);
		post.hide();
		postRepository.saveAndFlush(post);
		if (post.getSharedPost() != null) {
			postRepository.decrementShareCount(post.getSharedPost().getId());
		}
		audit(adminId, "COMMUNITY_POST_HIDDEN", "COMMUNITY_POST", postId,
				CommunityContentStatus.ACTIVE, CommunityContentStatus.HIDDEN, request.reason());
		publishModerated(post.getAuthor().getId(), postId, "POST", postId,
				CommunityContentStatus.HIDDEN, request.reason());
		return new CommunityModerationResponse("POST", postId, post.getStatus());
	}

	@Transactional
	public CommunityModerationResponse restorePost(
			Long postId,
			ModerateCommunityContentRequest request) {
		Long adminId = requireAdmin();
		CommunityPost post = postRepository.findByIdForModeration(postId)
				.orElseThrow(() -> new ResourceNotFoundException("Community post not found"));
		requireStatus(post.getStatus(), CommunityContentStatus.HIDDEN);
		if (post.getSharedPost() != null
				&& post.getSharedPost().getStatus() != CommunityContentStatus.ACTIVE) {
			throw new BusinessException(
					"COMMUNITY_ORIGINAL_POST_UNAVAILABLE",
					"The original post is unavailable",
					HttpStatus.CONFLICT);
		}
		post.restore();
		postRepository.saveAndFlush(post);
		if (post.getSharedPost() != null) {
			postRepository.incrementShareCount(post.getSharedPost().getId());
		}
		audit(adminId, "COMMUNITY_POST_RESTORED", "COMMUNITY_POST", postId,
				CommunityContentStatus.HIDDEN, CommunityContentStatus.ACTIVE, request.reason());
		publishModerated(post.getAuthor().getId(), postId, "POST", postId,
				CommunityContentStatus.ACTIVE, request.reason());
		return new CommunityModerationResponse("POST", postId, post.getStatus());
	}

	@Transactional
	public CommunityModerationResponse hideComment(
			Long commentId,
			ModerateCommunityContentRequest request) {
		Long adminId = requireAdmin();
		CommunityComment comment = commentRepository.findByIdForModeration(commentId)
				.orElseThrow(() -> new ResourceNotFoundException("Community comment not found"));
		requireStatus(comment.getStatus(), CommunityContentStatus.ACTIVE);
		comment.hide();
		commentRepository.saveAndFlush(comment);
		postRepository.decrementCommentCount(comment.getPost().getId());
		if (comment.getParentComment() != null) {
			commentRepository.decrementReplyCount(comment.getParentComment().getId());
		}
		audit(adminId, "COMMUNITY_COMMENT_HIDDEN", "COMMUNITY_COMMENT", commentId,
				CommunityContentStatus.ACTIVE, CommunityContentStatus.HIDDEN, request.reason());
		publishModerated(comment.getAuthor().getId(), comment.getPost().getId(), "COMMENT",
				commentId, CommunityContentStatus.HIDDEN, request.reason());
		return new CommunityModerationResponse("COMMENT", commentId, comment.getStatus());
	}

	@Transactional
	public CommunityModerationResponse restoreComment(
			Long commentId,
			ModerateCommunityContentRequest request) {
		Long adminId = requireAdmin();
		CommunityComment comment = commentRepository.findByIdForModeration(commentId)
				.orElseThrow(() -> new ResourceNotFoundException("Community comment not found"));
		requireStatus(comment.getStatus(), CommunityContentStatus.HIDDEN);
		if (comment.getPost().getStatus() != CommunityContentStatus.ACTIVE
				|| (comment.getParentComment() != null
					&& comment.getParentComment().getStatus() != CommunityContentStatus.ACTIVE)) {
			throw new BusinessException(
					"COMMUNITY_PARENT_CONTENT_UNAVAILABLE",
					"The post or parent comment is unavailable",
					HttpStatus.CONFLICT);
		}
		comment.restore();
		commentRepository.saveAndFlush(comment);
		postRepository.incrementCommentCount(comment.getPost().getId());
		if (comment.getParentComment() != null) {
			commentRepository.incrementReplyCount(comment.getParentComment().getId());
		}
		audit(adminId, "COMMUNITY_COMMENT_RESTORED", "COMMUNITY_COMMENT", commentId,
				CommunityContentStatus.HIDDEN, CommunityContentStatus.ACTIVE, request.reason());
		publishModerated(comment.getAuthor().getId(), comment.getPost().getId(), "COMMENT",
				commentId, CommunityContentStatus.ACTIVE, request.reason());
		return new CommunityModerationResponse("COMMENT", commentId, comment.getStatus());
	}

	private Long requireAdmin() {
		Long adminId = currentUserProvider.requireUserId();
		User admin = accessService.requireActiveUser(adminId);
		if (admin.getRole() != UserRole.ADMIN) {
			throw new BusinessException(
					"ADMIN_ACCESS_REQUIRED",
					"Administrator access is required",
					HttpStatus.FORBIDDEN);
		}
		return adminId;
	}

	private void requireStatus(
			CommunityContentStatus actual,
			CommunityContentStatus expected) {
		if (actual != expected) {
			throw new BusinessException(
					"COMMUNITY_MODERATION_TRANSITION_NOT_ALLOWED",
					"Community content cannot perform this moderation transition",
					HttpStatus.CONFLICT);
		}
	}

	private void audit(
			Long adminId,
			String action,
			String targetType,
			Long targetId,
			CommunityContentStatus oldStatus,
			CommunityContentStatus newStatus,
			String reason) {
		adminAuditService.record(
				adminId,
				action,
				targetType,
				targetId,
				oldStatus.name(),
				newStatus.name(),
				reason.strip());
	}

	private void publishModerated(
			Long recipientId,
			Long postId,
			String targetType,
			Long targetId,
			CommunityContentStatus status,
			String reason) {
		eventPublisher.publishEvent(new CommunityContentModeratedEvent(
				recipientId, postId, targetType, targetId, status, reason.strip()));
	}
}
