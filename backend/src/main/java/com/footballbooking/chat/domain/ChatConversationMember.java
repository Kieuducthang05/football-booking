package com.footballbooking.chat.domain;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

@Entity
@Table(name = "chat_conversation_members")
public class ChatConversationMember {

	@EmbeddedId
	private ChatConversationMemberId id;

	@Column(name = "joined_at", nullable = false, updatable = false)
	private Instant joinedAt;

	@Column(name = "last_read_message_id")
	private Long lastReadMessageId;

	@Column(name = "last_read_at")
	private Instant lastReadAt;

	@Column(name = "unread_count", nullable = false)
	private int unreadCount;

	@Column(name = "muted_at")
	private Instant mutedAt;

	@Column(name = "archived_at")
	private Instant archivedAt;

	@Column(name = "deleted_at")
	private Instant deletedAt;

	@Version
	@Column(nullable = false)
	private long version;

	protected ChatConversationMember() {
	}

	private ChatConversationMember(Long conversationId, Long userId, Instant joinedAt) {
		this.id = new ChatConversationMemberId(conversationId, userId);
		this.joinedAt = joinedAt;
	}

	public static ChatConversationMember join(
			Long conversationId,
			Long userId,
			Instant joinedAt) {
		return new ChatConversationMember(conversationId, userId, joinedAt);
	}

	public void incrementUnread() {
		if (unreadCount == Integer.MAX_VALUE) {
			throw new IllegalStateException("Unread count limit reached");
		}
		unreadCount++;
	}

	public boolean markRead(Long messageId, int remainingUnread, Instant now) {
		if (messageId == null
				|| (lastReadMessageId != null && messageId <= lastReadMessageId)) {
			return false;
		}
		lastReadMessageId = messageId;
		lastReadAt = now;
		unreadCount = Math.max(0, remainingUnread);
		return true;
	}

	public void clearUnread() {
		unreadCount = 0;
	}

	public void setMuted(boolean muted, Instant now) {
		mutedAt = muted ? now : null;
	}

	public void setArchived(boolean archived, Instant now) {
		archivedAt = archived ? now : null;
	}

	public Long getConversationId() {
		return id.getConversationId();
	}

	public Long getUserId() {
		return id.getUserId();
	}

	public Instant getJoinedAt() {
		return joinedAt;
	}

	public Long getLastReadMessageId() {
		return lastReadMessageId;
	}

	public Instant getLastReadAt() {
		return lastReadAt;
	}

	public int getUnreadCount() {
		return unreadCount;
	}

	public Instant getMutedAt() {
		return mutedAt;
	}

	public Instant getArchivedAt() {
		return archivedAt;
	}

	public Instant getDeletedAt() {
		return deletedAt;
	}
}
