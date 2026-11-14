package com.footballbooking.common.ratelimit;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("app.security.activity-rate-limit")
public record ActivityRateLimitProperties(
		boolean enabled,
		int maxTrackedKeys,
		Limit createPost,
		Limit updatePost,
		Limit sharePost,
		Limit comment,
		Limit reaction,
		Limit report,
		Limit postUpload,
		Limit createConversation,
		Limit sendMessage,
		Limit chatUpload,
		Limit userSearch,
		Limit fileUpload,
		Limit accountSecurity) {

	public ActivityRateLimitProperties {
		if (accountSecurity == null) accountSecurity = new Limit(5, Duration.ofMinutes(15));
		if (maxTrackedKeys < 1) {
			throw new IllegalStateException("Activity rate limit max tracked keys must be positive");
		}
		requireLimit(createPost, "create-post");
		requireLimit(updatePost, "update-post");
		requireLimit(sharePost, "share-post");
		requireLimit(comment, "comment");
		requireLimit(reaction, "reaction");
		requireLimit(report, "report");
		requireLimit(postUpload, "post-upload");
		requireLimit(createConversation, "create-conversation");
		requireLimit(sendMessage, "send-message");
		requireLimit(chatUpload, "chat-upload");
		requireLimit(userSearch, "user-search");
		requireLimit(fileUpload, "file-upload");
	}

	public Limit limitFor(ActivityRateLimitAction action) {
		return switch (action) {
			case ACCOUNT_SECURITY -> accountSecurity;
			case CREATE_POST -> createPost;
			case UPDATE_POST -> updatePost;
			case SHARE_POST -> sharePost;
			case COMMENT -> comment;
			case REACTION -> reaction;
			case REPORT -> report;
			case POST_UPLOAD -> postUpload;
			case FILE_UPLOAD -> fileUpload;
			case CREATE_CONVERSATION -> createConversation;
			case SEND_MESSAGE -> sendMessage;
			case CHAT_UPLOAD -> chatUpload;
			case USER_SEARCH -> userSearch;
		};
	}

	private static void requireLimit(Limit limit, String name) {
		if (limit == null) {
			throw new IllegalStateException("Activity rate limit " + name + " must be configured");
		}
	}

	public record Limit(int maxRequests, Duration window) {

		public Limit {
			if (maxRequests < 1) {
				throw new IllegalStateException("Activity rate limit max requests must be positive");
			}
			if (window == null || window.toMillis() < 1000) {
				throw new IllegalStateException(
						"Activity rate limit window must be at least one second");
			}
		}
	}
}
