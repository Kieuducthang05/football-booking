package com.footballbooking.community.application;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.footballbooking.common.exception.BusinessException;
import com.footballbooking.common.exception.ResourceNotFoundException;
import com.footballbooking.community.domain.CommunityComment;
import com.footballbooking.community.domain.CommunityPost;
import com.footballbooking.community.infrastructure.CommunityCommentRepository;
import com.footballbooking.safety.application.ContentReportTargetValidator;
import com.footballbooking.safety.domain.ContentReportTargetType;

@Component
public class CommunityReportTargetValidator implements ContentReportTargetValidator {

	private final CommunityAccessService accessService;

	public CommunityReportTargetValidator(CommunityAccessService accessService) {
		this.accessService = accessService;
	}

	@Override
	public ContentReportTargetType targetType() {
		return ContentReportTargetType.POST;
	}

	@Override
	@Transactional(readOnly = true)
	public void validateTarget(Long targetId, Long reporterId) {
		CommunityPost post = accessService.requireVisiblePost(targetId, reporterId);
		if (post.getAuthor().getId().equals(reporterId)) {
			throw new BusinessException(
					"SELF_REPORT_NOT_ALLOWED",
					"You cannot report your own content",
					HttpStatus.CONFLICT);
		}
	}

	@Component
	public static class CommentValidator implements ContentReportTargetValidator {

		private final CommunityCommentRepository commentRepository;
		private final CommunityAccessService accessService;

		public CommentValidator(
				CommunityCommentRepository commentRepository,
				CommunityAccessService accessService) {
			this.commentRepository = commentRepository;
			this.accessService = accessService;
		}

		@Override
		public ContentReportTargetType targetType() {
			return ContentReportTargetType.COMMENT;
		}

		@Override
		@Transactional(readOnly = true)
		public void validateTarget(Long targetId, Long reporterId) {
			CommunityComment comment = commentRepository.findActiveById(targetId)
					.orElseThrow(() -> new ResourceNotFoundException("Community comment not found"));
			accessService.requireVisiblePost(comment.getPost().getId(), reporterId);
			if (comment.getAuthor().getId().equals(reporterId)) {
				throw new BusinessException(
						"SELF_REPORT_NOT_ALLOWED",
						"You cannot report your own content",
						HttpStatus.CONFLICT);
			}
		}
	}
}
