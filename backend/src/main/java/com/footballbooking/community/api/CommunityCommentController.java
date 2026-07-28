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
import com.footballbooking.community.application.CommunityCommentService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/community")
public class CommunityCommentController {

	private final CommunityCommentService commentService;
	private final ActivityRateLimitService rateLimitService;

	public CommunityCommentController(
			CommunityCommentService commentService,
			ActivityRateLimitService rateLimitService) {
		this.commentService = commentService;
		this.rateLimitService = rateLimitService;
	}

	@GetMapping("/posts/{postId}/comments")
	public CursorPageResponse<CommentResponse> comments(
			@PathVariable Long postId,
			@RequestParam(required = false) String cursor,
			@RequestParam(defaultValue = "20") int size) {
		return commentService.comments(postId, cursor, size);
	}

	@PostMapping("/posts/{postId}/comments")
	@ResponseStatus(HttpStatus.CREATED)
	public CommentResponse create(
			@PathVariable Long postId,
			@Valid @RequestBody CreateCommentRequest request) {
		rateLimitService.check(ActivityRateLimitAction.COMMENT);
		return commentService.create(postId, request);
	}

	@GetMapping("/comments/{commentId}/replies")
	public CursorPageResponse<CommentResponse> replies(
			@PathVariable Long commentId,
			@RequestParam(required = false) String cursor,
			@RequestParam(defaultValue = "20") int size) {
		return commentService.replies(commentId, cursor, size);
	}

	@PostMapping("/comments/{commentId}/replies")
	@ResponseStatus(HttpStatus.CREATED)
	public CommentResponse reply(
			@PathVariable Long commentId,
			@Valid @RequestBody CreateCommentRequest request) {
		rateLimitService.check(ActivityRateLimitAction.COMMENT);
		return commentService.reply(commentId, request);
	}

	@PatchMapping("/comments/{commentId}")
	public CommentResponse update(
			@PathVariable Long commentId,
			@Valid @RequestBody UpdateCommentRequest request) {
		return commentService.update(commentId, request);
	}

	@DeleteMapping("/comments/{commentId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void delete(@PathVariable Long commentId) {
		commentService.delete(commentId);
	}
}
