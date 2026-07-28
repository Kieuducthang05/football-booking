package com.footballbooking.chat.application;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.footballbooking.chat.api.ChatAttachmentResponse;
import com.footballbooking.chat.api.ChatUserResponse;
import com.footballbooking.chat.api.ConversationResponse;
import com.footballbooking.chat.api.LastMessageResponse;
import com.footballbooking.chat.api.MessageResponse;
import com.footballbooking.chat.domain.ChatConversation;
import com.footballbooking.chat.domain.ChatConversationMember;
import com.footballbooking.chat.domain.ChatMessage;
import com.footballbooking.chat.domain.ChatMessageAttachment;
import com.footballbooking.chat.domain.MessageStatus;
import com.footballbooking.chat.infrastructure.ChatConversationMemberRepository;
import com.footballbooking.chat.infrastructure.ChatMessageAttachmentRepository;
import com.footballbooking.chat.infrastructure.ChatMessageRepository;
import com.footballbooking.common.exception.ResourceNotFoundException;
import com.footballbooking.file.application.StoredFileDescriptor;
import com.footballbooking.file.application.StoredFileService;
import com.footballbooking.user.domain.User;
import com.footballbooking.user.infrastructure.UserRepository;

@Component
public class ChatResponseAssembler {

	private static final String DELETED_PLACEHOLDER = "Tin nhắn đã được thu hồi";
	private static final int PREVIEW_LENGTH = 120;

	private final ChatConversationMemberRepository memberRepository;
	private final ChatMessageRepository messageRepository;
	private final ChatMessageAttachmentRepository attachmentRepository;
	private final UserRepository userRepository;
	private final StoredFileService storedFileService;
	private final ChatAccessService accessService;
	private final ChatPresenceService presenceService;

	public ChatResponseAssembler(
			ChatConversationMemberRepository memberRepository,
			ChatMessageRepository messageRepository,
			ChatMessageAttachmentRepository attachmentRepository,
			UserRepository userRepository,
			StoredFileService storedFileService,
			ChatAccessService accessService,
			ChatPresenceService presenceService) {
		this.memberRepository = memberRepository;
		this.messageRepository = messageRepository;
		this.attachmentRepository = attachmentRepository;
		this.userRepository = userRepository;
		this.storedFileService = storedFileService;
		this.accessService = accessService;
		this.presenceService = presenceService;
	}

	@Transactional(readOnly = true)
	public ConversationResponse conversation(
			ChatConversation conversation,
			Long viewerId) {
		List<ChatConversationMember> members =
				accessService.requireDirectMembers(conversation.getId());
		ChatConversationMember mine = members.stream()
				.filter(member -> member.getUserId().equals(viewerId))
				.findFirst()
				.orElseThrow(() -> new ResourceNotFoundException("Conversation not found"));
		Long otherUserId = accessService.otherUserId(members, viewerId);
		ChatConversationMember otherMember = members.stream()
				.filter(member -> member.getUserId().equals(otherUserId))
				.findFirst()
				.orElseThrow(() -> new ResourceNotFoundException("Conversation participant not found"));
		User other = userRepository.findById(otherUserId)
				.orElseThrow(() -> new ResourceNotFoundException("Conversation participant not found"));
		boolean blocked = accessService.isBlocked(viewerId, otherUserId);
		boolean blockedByMe = accessService.hasBlocked(viewerId, otherUserId);
		boolean blockedByOther = accessService.hasBlocked(otherUserId, viewerId);
		LastMessageResponse lastMessage = conversation.getLastMessageId() == null
				? null
				: messageRepository.findById(conversation.getLastMessageId())
						.map(this::lastMessage)
						.orElse(null);
		return new ConversationResponse(
				conversation.getId(),
				conversation.getType(),
				ChatUserResponse.from(
						other,
						!blocked && presenceService.isOnline(otherUserId)),
				lastMessage,
				mine.getUnreadCount(),
				mine.getLastReadMessageId(),
				otherMember.getLastReadMessageId(),
				mine.getMutedAt() != null,
				mine.getArchivedAt() != null,
				blocked,
				blockedByMe,
				blockedByOther,
				conversation.getUpdatedAt());
	}

	@Transactional(readOnly = true)
	public List<ConversationResponse> conversations(
			List<ChatConversation> conversations,
			Long viewerId) {
		return conversations.stream()
				.map(conversation -> conversation(conversation, viewerId))
				.toList();
	}

	@Transactional(readOnly = true)
	public MessageResponse message(ChatMessage message, Long viewerId) {
		return messages(List.of(message), viewerId).getFirst();
	}

	@Transactional(readOnly = true)
	public List<MessageResponse> messages(
			List<ChatMessage> messages,
			Long viewerId) {
		if (messages.isEmpty()) {
			return List.of();
		}
		List<Long> messageIds = messages.stream().map(ChatMessage::getId).toList();
		List<ChatMessageAttachment> attachments =
				attachmentRepository.findAllByIdMessageIdInOrderByIdMessageIdAscPositionAsc(
						messageIds);
		List<Long> fileIds = attachments.stream()
				.map(ChatMessageAttachment::getFileId)
				.toList();
		Map<Long, StoredFileDescriptor> filesById = new HashMap<>();
		for (StoredFileDescriptor file : storedFileService.findDescriptors(fileIds)) {
			filesById.put(file.id(), file);
		}
		Map<Long, List<ChatAttachmentResponse>> attachmentsByMessage = new HashMap<>();
		for (ChatMessageAttachment attachment : attachments) {
			StoredFileDescriptor file = filesById.get(attachment.getFileId());
			if (file == null) {
				continue;
			}
			attachmentsByMessage.computeIfAbsent(
					attachment.getMessageId(),
					ignored -> new ArrayList<>())
					.add(new ChatAttachmentResponse(
							file.id(),
							file.originalFileName(),
							file.contentType(),
							file.fileSize(),
							"/api/files/" + file.id() + "/content"));
		}
		return messages.stream()
				.map(message -> new MessageResponse(
						message.getId(),
						message.getConversationId(),
						message.getSenderId(),
						message.getClientMessageId(),
						message.getType(),
						message.getStatus() == MessageStatus.ACTIVE
								? message.getContent()
								: DELETED_PLACEHOLDER,
						message.getStatus() == MessageStatus.ACTIVE
								? attachmentsByMessage.getOrDefault(message.getId(), List.of())
								: List.of(),
						message.getStatus(),
						message.getEditedAt(),
						message.getCreatedAt(),
						message.getSenderId().equals(viewerId)))
				.toList();
	}

	private LastMessageResponse lastMessage(ChatMessage message) {
		String preview;
		if (message.getStatus() == MessageStatus.DELETED_FOR_EVERYONE) {
			preview = DELETED_PLACEHOLDER;
		}
		else if (message.getContent() == null) {
			preview = "Đã gửi một tệp đính kèm";
		}
		else {
			String content = message.getContent();
			preview = content.length() <= PREVIEW_LENGTH
					? content
					: content.substring(0, PREVIEW_LENGTH) + "…";
		}
		return new LastMessageResponse(
				message.getId(),
				preview,
				message.getSenderId(),
				message.getStatus(),
				message.getCreatedAt());
	}
}
