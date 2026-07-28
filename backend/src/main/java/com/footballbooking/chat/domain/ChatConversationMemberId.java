package com.footballbooking.chat.domain;

import java.io.Serializable;
import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

@Embeddable
public class ChatConversationMemberId implements Serializable {

	@Column(name = "conversation_id")
	private Long conversationId;

	@Column(name = "user_id")
	private Long userId;

	protected ChatConversationMemberId() {
	}

	public ChatConversationMemberId(Long conversationId, Long userId) {
		this.conversationId = conversationId;
		this.userId = userId;
	}

	public Long getConversationId() {
		return conversationId;
	}

	public Long getUserId() {
		return userId;
	}

	@Override
	public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof ChatConversationMemberId that)) return false;
		return Objects.equals(conversationId, that.conversationId)
				&& Objects.equals(userId, that.userId);
	}

	@Override
	public int hashCode() {
		return Objects.hash(conversationId, userId);
	}
}
