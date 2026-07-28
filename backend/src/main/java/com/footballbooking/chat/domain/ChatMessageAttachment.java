package com.footballbooking.chat.domain;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

@Entity
@Table(name = "chat_message_attachments")
public class ChatMessageAttachment {

	@EmbeddedId
	private ChatMessageAttachmentId id;

	@Column(nullable = false)
	private short position;

	protected ChatMessageAttachment() {
	}

	private ChatMessageAttachment(Long messageId, Long fileId, short position) {
		this.id = new ChatMessageAttachmentId(messageId, fileId);
		this.position = position;
	}

	public static ChatMessageAttachment attach(
			Long messageId,
			Long fileId,
			int position) {
		return new ChatMessageAttachment(messageId, fileId, (short) position);
	}

	public Long getMessageId() {
		return id.getMessageId();
	}

	public Long getFileId() {
		return id.getFileId();
	}

	public short getPosition() {
		return position;
	}
}
