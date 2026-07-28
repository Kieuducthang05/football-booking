package com.footballbooking.community.api;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.footballbooking.community.application.CommunityReactionService;
import com.footballbooking.common.ratelimit.ActivityRateLimitAction;
import com.footballbooking.common.ratelimit.ActivityRateLimitService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/community/posts/{postId}/reaction")
public class CommunityReactionController {

	private final CommunityReactionService reactionService;
	private final ActivityRateLimitService rateLimitService;

	public CommunityReactionController(
			CommunityReactionService reactionService,
			ActivityRateLimitService rateLimitService) {
		this.reactionService = reactionService;
		this.rateLimitService = rateLimitService;
	}

	@PutMapping
	public ReactionResponse set(
			@PathVariable Long postId,
			@Valid @RequestBody SetReactionRequest request) {
		rateLimitService.check(ActivityRateLimitAction.REACTION);
		return reactionService.set(postId, request);
	}

	@DeleteMapping
	public ReactionResponse remove(@PathVariable Long postId) {
		rateLimitService.check(ActivityRateLimitAction.REACTION);
		return reactionService.remove(postId);
	}
}
