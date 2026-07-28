package com.footballbooking.chat.domain;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

@Entity
@Table(name = "chat_conversations")
public class ChatConversation {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private ConversationType type;

	@Column(name = "direct_key", nullable = false, length = 100)
	private String directKey;

	@Column(name = "created_by", nullable = false)
	private Long createdBy;

	@Column(name = "last_message_id")
	private Long lastMessageId;

	@Column(name = "last_message_at")
	private Instant lastMessageAt;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	@Version
	@Column(nullable = false)
	private long version;

	protected ChatConversation() {
	}

	private ChatConversation(String directKey, Long createdBy, Instant now) {
		this.type = ConversationType.DIRECT;
		this.directKey = directKey;
		this.createdBy = createdBy;
		this.createdAt = now;
		this.updatedAt = now;
	}

	public static ChatConversation direct(String directKey, Long createdBy, Instant now) {
		return new ChatConversation(directKey, createdBy, now);
	}

	public void updateLastMessage(Long messageId, Instant messageAt) {
		this.lastMessageId = messageId;
		this.lastMessageAt = messageAt;
		this.updatedAt = messageAt;
	}

	public void touch(Instant now) {
		this.updatedAt = now;
	}

	public Instant sortTimestamp() {
		return lastMessageAt == null ? createdAt : lastMessageAt;
	}

	public Long getId() {
		return id;
	}

	public ConversationType getType() {
		return type;
	}

	public String getDirectKey() {
		return directKey;
	}

	public Long getCreatedBy() {
		return createdBy;
	}

	public Long getLastMessageId() {
		return lastMessageId;
	}

	public Instant getLastMessageAt() {
		return lastMessageAt;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	public Instant getUpdatedAt() {
		return updatedAt;
	}
}
