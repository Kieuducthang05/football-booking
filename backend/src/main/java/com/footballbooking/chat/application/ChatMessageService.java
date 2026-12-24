package com.footballbooking.chat.application;

import java.time.Clock;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.micrometer.core.instrument.Timer;
import com.footballbooking.chat.api.MessageResponse;
import com.footballbooking.chat.api.SendMessageRequest;
import com.footballbooking.chat.api.UpdateMessageRequest;
import com.footballbooking.chat.application.event.ChatMessageCreatedEvent;
import com.footballbooking.chat.application.event.ChatMessageUpdatedEvent;
import com.footballbooking.chat.domain.ChatConversation;
import com.footballbooking.chat.domain.ChatConversationMember;
import com.footballbooking.chat.domain.ChatMessage;
import com.footballbooking.chat.domain.ChatMessageAttachment;
import com.footballbooking.chat.domain.MessageStatus;
import com.footballbooking.chat.domain.MessageType;
import com.footballbooking.chat.infrastructure.ChatConversationMemberRepository;
import com.footballbooking.chat.infrastructure.ChatConversationRepository;
import com.footballbooking.chat.infrastructure.ChatMessageAttachmentRepository;
import com.footballbooking.chat.infrastructure.ChatMessageRepository;
import com.footballbooking.common.exception.BusinessException;
import com.footballbooking.common.exception.ResourceNotFoundException;
import com.footballbooking.common.ratelimit.ActivityRateLimitAction;
import com.footballbooking.common.ratelimit.ActivityRateLimitService;
import com.footballbooking.config.security.CurrentUserProvider;
import com.footballbooking.file.application.StoredFileDescriptor;
import com.footballbooking.file.application.StoredFileService;
import com.footballbooking.file.domain.StoredFilePurpose;
import com.footballbooking.user.domain.User;
import com.footballbooking.user.infrastructure.UserRepository;

@Service
public class ChatMessageService {

	private final ChatMessageRepository messageRepository;
	private final ChatMessageAttachmentRepository attachmentRepository;
	private final ChatConversationRepository conversationRepository;
	private final ChatConversationMemberRepository memberRepository;
	private final UserRepository userRepository;
	private final StoredFileService storedFileService;
	private final ChatAccessService accessService;
	private final ChatResponseAssembler responseAssembler;
	private final ChatProperties properties;
	private final CurrentUserProvider currentUserProvider;
	private final ActivityRateLimitService rateLimitService;
	private final ApplicationEventPublisher eventPublisher;
	private final Clock clock;
	private final ChatMetrics chatMetrics;

	public ChatMessageService(
			ChatMessageRepository messageRepository,
			ChatMessageAttachmentRepository attachmentRepository,
			ChatConversationRepository conversationRepository,
			ChatConversationMemberRepository memberRepository,
			UserRepository userRepository,
			StoredFileService storedFileService,
			ChatAccessService accessService,
			ChatResponseAssembler responseAssembler,
			ChatProperties properties,
			CurrentUserProvider currentUserProvider,
			ActivityRateLimitService rateLimitService,
			ApplicationEventPublisher eventPublisher,
			Clock clock,
			ChatMetrics chatMetrics) {
		this.messageRepository = messageRepository;
		this.attachmentRepository = attachmentRepository;
		this.conversationRepository = conversationRepository;
		this.memberRepository = memberRepository;
		this.userRepository = userRepository;
		this.storedFileService = storedFileService;
		this.accessService = accessService;
		this.responseAssembler = responseAssembler;
		this.properties = properties;
		this.currentUserProvider = currentUserProvider;
		this.rateLimitService = rateLimitService;
		this.eventPublisher = eventPublisher;
		this.clock = clock;
		this.chatMetrics = chatMetrics;
	}

	@Transactional
	public MessageResponse send(Long conversationId, SendMessageRequest request) {
		Timer.Sample persistenceSample = chatMetrics.startMessagePersistence();
		try {
			MessageResponse response = sendMessage(conversationId, request);
			chatMetrics.messageSendSucceeded();
			return response;
		}
		catch (RuntimeException exception) {
			chatMetrics.messageSendFailed();
			throw exception;
		}
		finally {
			chatMetrics.stopMessagePersistence(persistenceSample);
		}
	}

	private MessageResponse sendMessage(
			Long conversationId,
			SendMessageRequest request) {
		Long senderId = currentUserProvider.requireUserId();
		User sender = userRepository.findByIdForUpdate(senderId)
				.filter(User::isActive)
				.orElseThrow(() -> new ResourceNotFoundException("User not found"));
		ChatMessage existing = messageRepository.findBySenderIdAndClientMessageId(
				senderId,
				request.clientMessageId())
				.orElse(null);
		if (existing != null) {
			return requireSameConversation(existing, conversationId, senderId);
		}

		ChatConversation conversation = conversationRepository.findOwnedByIdForUpdate(
				conversationId,
				senderId)
				.orElseThrow(() -> new ResourceNotFoundException("Conversation not found"));
		existing = messageRepository.findBySenderIdAndClientMessageId(
				senderId,
				request.clientMessageId())
				.orElse(null);
		if (existing != null) {
			return requireSameConversation(existing, conversationId, senderId);
		}

		List<ChatConversationMember> members = memberRepository.findAllForUpdate(conversationId);
		if (members.size() != 2) {
			throw new IllegalStateException(
					"Direct conversation must contain exactly two members");
		}
		Long recipientId = accessService.otherUserId(members, senderId);
		accessService.requireActiveUser(recipientId);
		accessService.requireCanMessage(senderId, recipientId);

		String content = normalizeContent(request.content());
		List<Long> attachmentIds = validateAttachmentIds(request.attachmentFileIds());
		if (content == null && attachmentIds.isEmpty()) {
			throw validationError("A message must contain text or an attachment");
		}
		rateLimitService.check(ActivityRateLimitAction.SEND_MESSAGE, senderId);
		List<StoredFileDescriptor> files = storedFileService.attachOwnedTemporaryFiles(
				senderId,
				StoredFilePurpose.CHAT_ATTACHMENT,
				attachmentIds);
		Instant now = clock.instant();
		ChatMessage message = messageRepository.saveAndFlush(ChatMessage.create(
				conversationId,
				senderId,
				request.clientMessageId(),
				messageType(content, files),
				content,
				now));
		for (int position = 0; position < attachmentIds.size(); position++) {
			attachmentRepository.save(ChatMessageAttachment.attach(
					message.getId(),
					attachmentIds.get(position),
					position));
		}
		attachmentRepository.flush();

		ChatConversationMember recipient = members.stream()
				.filter(member -> member.getUserId().equals(recipientId))
				.findFirst()
				.orElseThrow();
		recipient.incrementUnread();
		memberRepository.saveAndFlush(recipient);
		conversation.updateLastMessage(message.getId(), message.getCreatedAt());
		conversationRepository.saveAndFlush(conversation);

		eventPublisher.publishEvent(new ChatMessageCreatedEvent(
				conversationId,
				message.getId(),
				senderId,
				recipientId,
				preview(content, files)));
		return responseAssembler.message(message, senderId);
	}

	@Transactional
	public MessageResponse update(Long messageId, UpdateMessageRequest request) {
		Long userId = currentUserProvider.requireUserId();
		accessService.requireActiveUser(userId);
		ChatMessage message = requireOwnedActiveMessage(messageId, userId);
		Instant now = clock.instant();
		requireWithinEditWindow(message, now);
		// Editing carries new content to the peer just like sending a message.
		Long otherId = accessService.otherUserId(
				accessService.requireDirectMembers(message.getConversationId()), userId);
		accessService.requireCanMessage(userId, otherId);
		String content = normalizeContent(request.content());
		if (content == null) {
			throw validationError("Message content is required");
		}
		boolean hasAttachments = attachmentRepository.countByIdMessageId(messageId) > 0;
		message.edit(content, hasAttachments ? MessageType.MIXED : MessageType.TEXT, now);
		messageRepository.saveAndFlush(message);
		ChatConversation conversation = conversationRepository.findOwnedByIdForUpdate(
				message.getConversationId(),
				userId)
				.orElseThrow(() -> new ResourceNotFoundException("Conversation not found"));
		conversation.touch(now);
		conversationRepository.saveAndFlush(conversation);
		publishUpdated(message, userId, false);
		return responseAssembler.message(message, userId);
	}

	@Transactional
	public MessageResponse delete(Long messageId) {
		Long userId = currentUserProvider.requireUserId();
		accessService.requireActiveUser(userId);
		ChatMessage message = requireOwnedActiveMessage(messageId, userId);
		Instant now = clock.instant();
		requireWithinEditWindow(message, now);
		message.deleteForEveryone(now);
		messageRepository.saveAndFlush(message);
		ChatConversation conversation = conversationRepository.findOwnedByIdForUpdate(
				message.getConversationId(),
				userId)
				.orElseThrow(() -> new ResourceNotFoundException("Conversation not found"));
		conversation.touch(now);
		conversationRepository.saveAndFlush(conversation);
		publishUpdated(message, userId, true);
		return responseAssembler.message(message, userId);
	}

	private MessageResponse requireSameConversation(
			ChatMessage existing,
			Long conversationId,
			Long senderId) {
		if (!existing.getConversationId().equals(conversationId)) {
			throw new BusinessException(
					"CLIENT_MESSAGE_ID_REUSED",
					"clientMessageId was already used in another conversation",
					HttpStatus.CONFLICT);
		}
		accessService.requireOwnedConversation(conversationId, senderId);
		return responseAssembler.message(existing, senderId);
	}

	private ChatMessage requireOwnedActiveMessage(Long messageId, Long userId) {
		ChatMessage message = messageRepository.findByIdForUpdate(messageId)
				.filter(candidate -> candidate.getSenderId().equals(userId))
				.orElseThrow(() -> new ResourceNotFoundException("Message not found"));
		if (message.getStatus() != MessageStatus.ACTIVE) {
			throw new BusinessException(
					"MESSAGE_NOT_EDITABLE",
					"Only active messages can be changed",
					HttpStatus.CONFLICT);
		}
		return message;
	}

	private void requireWithinEditWindow(ChatMessage message, Instant now) {
		if (message.getCreatedAt().plus(properties.editWindow()).isBefore(now)) {
			throw new BusinessException(
					"MESSAGE_EDIT_WINDOW_EXPIRED",
					"The message edit window has expired",
					HttpStatus.CONFLICT);
		}
	}

	private void publishUpdated(ChatMessage message, Long userId, boolean deleted) {
		List<ChatConversationMember> members =
				accessService.requireDirectMembers(message.getConversationId());
		Long otherId = accessService.otherUserId(members, userId);
		eventPublisher.publishEvent(new ChatMessageUpdatedEvent(
				message.getConversationId(),
				message.getId(),
				userId,
				otherId,
				deleted));
	}

	private String normalizeContent(String value) {
		if (value == null || value.isBlank()) {
			return null;
		}
		String content = value.strip();
		if (content.length() > properties.messageMaxLength()) {
			throw validationError(
					"Message content must not exceed "
							+ properties.messageMaxLength() + " characters");
		}
		return content;
	}

	private List<Long> validateAttachmentIds(List<Long> attachmentIds) {
		if (attachmentIds.size() > properties.maxAttachments()) {
			throw validationError(
					"A message can contain at most "
							+ properties.maxAttachments() + " attachments");
		}
		if (new HashSet<>(attachmentIds).size() != attachmentIds.size()
				|| attachmentIds.stream().anyMatch(id -> id == null || id < 1)) {
			throw validationError("Attachment file IDs must be positive and unique");
		}
		return List.copyOf(attachmentIds);
	}

	private MessageType messageType(
			String content,
			List<StoredFileDescriptor> files) {
		if (content != null && !files.isEmpty()) {
			return MessageType.MIXED;
		}
		if (files.isEmpty()) {
			return MessageType.TEXT;
		}
		return files.stream().allMatch(file -> file.contentType().startsWith("image/"))
				? MessageType.IMAGE
				: MessageType.FILE;
	}

	private String preview(String content, List<StoredFileDescriptor> files) {
		String value = content == null ? "Đã gửi một tệp đính kèm" : content;
		return value.length() <= 120 ? value : value.substring(0, 120) + "…";
	}

	private BusinessException validationError(String message) {
		return new BusinessException("VALIDATION_ERROR", message, HttpStatus.BAD_REQUEST);
	}
}
