package com.footballbooking.community.api;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.footballbooking.common.api.CursorPageResponse;
import com.footballbooking.common.ratelimit.ActivityRateLimitAction;
import com.footballbooking.common.ratelimit.ActivityRateLimitService;
import com.footballbooking.community.application.CommunityFeedService;
import com.footballbooking.community.application.CommunityPostService;
import com.footballbooking.community.application.CommunityShareService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/community")
public class CommunityPostController {

	private final CommunityFeedService feedService;
	private final CommunityPostService postService;
	private final CommunityShareService shareService;
	private final ActivityRateLimitService rateLimitService;

	public CommunityPostController(
			CommunityFeedService feedService,
			CommunityPostService postService,
			CommunityShareService shareService,
			ActivityRateLimitService rateLimitService) {
		this.feedService = feedService;
		this.postService = postService;
		this.shareService = shareService;
		this.rateLimitService = rateLimitService;
	}

	@GetMapping("/posts")
	public CursorPageResponse<PostResponse> feed(
			@RequestParam(required = false) String cursor,
			@RequestParam(defaultValue = "20") int size) {
		return feedService.feed(cursor, size);
	}

	@PostMapping("/posts")
	@ResponseStatus(HttpStatus.CREATED)
	public PostResponse create(@Valid @RequestBody CreatePostRequest request) {
		rateLimitService.check(ActivityRateLimitAction.CREATE_POST);
		return postService.create(request);
	}

	@GetMapping("/posts/{postId}")
	public PostResponse get(@PathVariable Long postId) {
		return postService.get(postId);
	}

	@PatchMapping("/posts/{postId}")
	public PostResponse update(
			@PathVariable Long postId,
			@Valid @RequestBody UpdatePostRequest request) {
		rateLimitService.check(ActivityRateLimitAction.UPDATE_POST);
		return postService.update(postId, request);
	}

	@DeleteMapping("/posts/{postId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void delete(@PathVariable Long postId) {
		postService.delete(postId);
	}

	@GetMapping("/users/{userId}/posts")
	public CursorPageResponse<PostResponse> userPosts(
			@PathVariable Long userId,
			@RequestParam(required = false) String cursor,
			@RequestParam(defaultValue = "20") int size) {
		return feedService.userPosts(userId, cursor, size);
	}

	@PostMapping("/posts/{postId}/shares")
	@ResponseStatus(HttpStatus.CREATED)
	public PostResponse share(
			@PathVariable Long postId,
			@Valid @RequestBody CreateShareRequest request) {
		rateLimitService.check(ActivityRateLimitAction.SHARE_POST);
		return shareService.share(postId, request);
	}
}
