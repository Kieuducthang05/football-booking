package com.footballbooking.community.application;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;

import com.footballbooking.admin.application.AdminAuditService;
import com.footballbooking.common.exception.BusinessException;
import com.footballbooking.community.api.CounterRebuildResponse;
import com.footballbooking.community.infrastructure.CommunityCommentRepository;
import com.footballbooking.community.infrastructure.CommunityPostRepository;
import com.footballbooking.config.security.CurrentUserProvider;
import com.footballbooking.user.domain.User;
import com.footballbooking.user.domain.UserRole;

@Service
public class CommunityCounterService {

	private final CommunityPostRepository postRepository;
	private final CommunityCommentRepository commentRepository;
	private final CommunityAccessService accessService;
	private final CurrentUserProvider currentUserProvider;
	private final AdminAuditService adminAuditService;

	public CommunityCounterService(
			CommunityPostRepository postRepository,
			CommunityCommentRepository commentRepository,
			CommunityAccessService accessService,
			CurrentUserProvider currentUserProvider,
			AdminAuditService adminAuditService) {
		this.postRepository = postRepository;
		this.commentRepository = commentRepository;
		this.accessService = accessService;
		this.currentUserProvider = currentUserProvider;
		this.adminAuditService = adminAuditService;
	}

	@Transactional
	public CounterRebuildResponse rebuild() {
		Long adminId = currentUserProvider.requireUserId();
		User admin = accessService.requireActiveUser(adminId);
		if (admin.getRole() != UserRole.ADMIN) {
			throw new BusinessException(
					"ADMIN_ACCESS_REQUIRED",
					"Administrator access is required",
					HttpStatus.FORBIDDEN);
		}
		int posts = postRepository.rebuildAllCounters();
		int comments = commentRepository.rebuildAllReplyCounters();
		adminAuditService.record(
				adminId,
				"COMMUNITY_COUNTERS_REBUILT",
				"COMMUNITY",
				0L,
				null,
				"posts=%d,rootComments=%d".formatted(posts, comments),
				"Administrative counter repair");
		return new CounterRebuildResponse(posts, comments);
	}
}
