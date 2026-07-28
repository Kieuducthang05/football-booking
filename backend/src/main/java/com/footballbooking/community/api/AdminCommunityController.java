package com.footballbooking.community.api;

import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.footballbooking.community.application.CommunityCounterService;
import com.footballbooking.community.application.CommunityModerationService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/admin/community")
public class AdminCommunityController {

	private final CommunityModerationService moderationService;
	private final CommunityCounterService counterService;

	public AdminCommunityController(
			CommunityModerationService moderationService,
			CommunityCounterService counterService) {
		this.moderationService = moderationService;
		this.counterService = counterService;
	}

	@PatchMapping("/posts/{postId}/hide")
	public CommunityModerationResponse hidePost(
			@PathVariable Long postId,
			@Valid @RequestBody ModerateCommunityContentRequest request) {
		return moderationService.hidePost(postId, request);
	}

	@PatchMapping("/posts/{postId}/restore")
	public CommunityModerationResponse restorePost(
			@PathVariable Long postId,
			@Valid @RequestBody ModerateCommunityContentRequest request) {
		return moderationService.restorePost(postId, request);
	}

	@PatchMapping("/comments/{commentId}/hide")
	public CommunityModerationResponse hideComment(
			@PathVariable Long commentId,
			@Valid @RequestBody ModerateCommunityContentRequest request) {
		return moderationService.hideComment(commentId, request);
	}

	@PatchMapping("/comments/{commentId}/restore")
	public CommunityModerationResponse restoreComment(
			@PathVariable Long commentId,
			@Valid @RequestBody ModerateCommunityContentRequest request) {
		return moderationService.restoreComment(commentId, request);
	}

	@PostMapping("/counters/rebuild")
	public CounterRebuildResponse rebuildCounters() {
		return counterService.rebuild();
	}
}
