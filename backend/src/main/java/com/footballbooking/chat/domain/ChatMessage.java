package com.footballbooking.chat.domain;

import java.time.Instant;
import java.util.UUID;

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
@Table(name = "chat_messages")
public class ChatMessage {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "conversation_id", nullable = false)
	private Long conversationId;

	@Column(name = "sender_id", nullable = false)
	private Long senderId;

	@Column(name = "client_message_id", nullable = false)
	private UUID clientMessageId;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private MessageType type;

	@Column(length = 4000)
	private String content;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 30)
	private MessageStatus status;

	@Column(name = "edited_at")
	private Instant editedAt;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@Column(name = "deleted_at")
	private Instant deletedAt;

	@Version
	@Column(nullable = false)
	private long version;

	protected ChatMessage() {
	}

	private ChatMessage(
			Long conversationId,
			Long senderId,
			UUID clientMessageId,
			MessageType type,
			String content,
			Instant now) {
		this.conversationId = conversationId;
		this.senderId = senderId;
		this.clientMessageId = clientMessageId;
		this.type = type;
		this.content = content;
		this.status = MessageStatus.ACTIVE;
		this.createdAt = now;
	}

	public static ChatMessage create(
			Long conversationId,
			Long senderId,
			UUID clientMessageId,
			MessageType type,
			String content,
			Instant now) {
		return new ChatMessage(
				conversationId, senderId, clientMessageId, type, content, now);
	}

	public void edit(String content, MessageType type, Instant now) {
		if (status != MessageStatus.ACTIVE) {
			throw new IllegalStateException("Only active messages can be edited");
		}
		this.content = content;
		this.type = type;
		this.editedAt = now;
	}

	public void deleteForEveryone(Instant now) {
		if (status != MessageStatus.ACTIVE) {
			throw new IllegalStateException("Only active messages can be deleted");
		}
		status = MessageStatus.DELETED_FOR_EVERYONE;
		content = null;
		deletedAt = now;
	}

	public Long getId() {
		return id;
	}

	public Long getConversationId() {
		return conversationId;
	}

	public Long getSenderId() {
		return senderId;
	}

	public UUID getClientMessageId() {
		return clientMessageId;
	}

	public MessageType getType() {
		return type;
	}

	public String getContent() {
		return content;
	}

	public MessageStatus getStatus() {
		return status;
	}

	public Instant getEditedAt() {
		return editedAt;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	public Instant getDeletedAt() {
		return deletedAt;
	}
}
