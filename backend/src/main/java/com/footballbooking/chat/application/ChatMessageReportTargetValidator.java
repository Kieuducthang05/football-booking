package com.footballbooking.chat.application;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.footballbooking.chat.domain.ChatMessage;
import com.footballbooking.chat.domain.MessageStatus;
import com.footballbooking.chat.infrastructure.ChatConversationMemberRepository;
import com.footballbooking.chat.infrastructure.ChatMessageRepository;
import com.footballbooking.common.exception.BusinessException;
import com.footballbooking.common.exception.ResourceNotFoundException;
import com.footballbooking.safety.application.ContentReportTargetValidator;
import com.footballbooking.safety.domain.ContentReportTargetType;

@Component
public class ChatMessageReportTargetValidator
		implements ContentReportTargetValidator {

	private final ChatMessageRepository messageRepository;
	private final ChatConversationMemberRepository memberRepository;

	public ChatMessageReportTargetValidator(
			ChatMessageRepository messageRepository,
			ChatConversationMemberRepository memberRepository) {
		this.messageRepository = messageRepository;
		this.memberRepository = memberRepository;
	}

	@Override
	public ContentReportTargetType targetType() {
		return ContentReportTargetType.MESSAGE;
	}

	@Override
	@Transactional(readOnly = true)
	public void validateTarget(Long targetId, Long reporterId) {
		ChatMessage message = messageRepository.findById(targetId)
				.filter(candidate -> candidate.getStatus() == MessageStatus.ACTIVE)
				.orElseThrow(() -> new ResourceNotFoundException("Message not found"));
		if (!memberRepository.existsByIdConversationIdAndIdUserIdAndDeletedAtIsNull(
				message.getConversationId(),
				reporterId)) {
			throw new ResourceNotFoundException("Message not found");
		}
		if (message.getSenderId().equals(reporterId)) {
			throw new BusinessException(
					"SELF_REPORT_NOT_ALLOWED",
					"You cannot report your own message",
					HttpStatus.CONFLICT);
		}
	}
}
