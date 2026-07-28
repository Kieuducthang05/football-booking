package com.footballbooking.chat.domain;

import java.io.Serializable;
import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

@Embeddable
public class ChatMessageAttachmentId implements Serializable {

	@Column(name = "message_id")
	private Long messageId;

	@Column(name = "file_id")
	private Long fileId;

	protected ChatMessageAttachmentId() {
	}

	public ChatMessageAttachmentId(Long messageId, Long fileId) {
		this.messageId = messageId;
		this.fileId = fileId;
	}

	public Long getMessageId() {
		return messageId;
	}

	public Long getFileId() {
		return fileId;
	}

	@Override
	public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof ChatMessageAttachmentId that)) return false;
		return Objects.equals(messageId, that.messageId)
				&& Objects.equals(fileId, that.fileId);
	}

	@Override
	public int hashCode() {
		return Objects.hash(messageId, fileId);
	}
}
