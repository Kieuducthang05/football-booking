package com.footballbooking.chat.api;

import java.time.Instant;

import com.footballbooking.chat.domain.ConversationType;

public record ConversationResponse(
		Long id,
		ConversationType type,
		ChatUserResponse otherParticipant,
		LastMessageResponse lastMessage,
		int unreadCount,
		Long lastReadMessageId,
		Long otherParticipantLastReadMessageId,
		boolean muted,
		boolean archived,
		boolean blocked,
		boolean blockedByMe,
		boolean blockedByOther,
		Instant updatedAt) {
}
