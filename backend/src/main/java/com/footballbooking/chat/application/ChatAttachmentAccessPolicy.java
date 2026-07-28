package com.footballbooking.chat.application;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.footballbooking.chat.infrastructure.ChatMessageAttachmentRepository;
import com.footballbooking.file.application.StoredFileAccessPolicy;
import com.footballbooking.file.application.StoredFileDescriptor;
import com.footballbooking.file.domain.StoredFilePurpose;

@Component
public class ChatAttachmentAccessPolicy implements StoredFileAccessPolicy {

	private final ChatMessageAttachmentRepository attachmentRepository;

	public ChatAttachmentAccessPolicy(
			ChatMessageAttachmentRepository attachmentRepository) {
		this.attachmentRepository = attachmentRepository;
	}

	@Override
	public boolean supports(StoredFilePurpose purpose) {
		return purpose == StoredFilePurpose.CHAT_ATTACHMENT;
	}

	@Override
	@Transactional(readOnly = true)
	public boolean canAccess(Long userId, StoredFileDescriptor file) {
		return attachmentRepository.existsAccessibleAttachment(file.id(), userId);
	}
}
