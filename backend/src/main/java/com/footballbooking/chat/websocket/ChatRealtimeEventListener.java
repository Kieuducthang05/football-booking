package com.footballbooking.chat.websocket;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import com.footballbooking.chat.api.ConversationResponse;
import com.footballbooking.chat.api.MessageResponse;
import com.footballbooking.chat.api.ReadStateResponse;
import com.footballbooking.chat.application.ChatPresenceService;
import com.footballbooking.chat.application.ChatResponseAssembler;
import com.footballbooking.chat.application.event.ChatMessageCreatedEvent;
import com.footballbooking.chat.application.event.ChatMessageUpdatedEvent;
import com.footballbooking.chat.application.event.ChatNotificationRequestedEvent;
import com.footballbooking.chat.application.event.ChatReadUpdatedEvent;
import com.footballbooking.chat.domain.ChatConversationMember;
import com.footballbooking.chat.infrastructure.ChatConversationMemberRepository;
import com.footballbooking.chat.infrastructure.ChatConversationRepository;
import com.footballbooking.chat.infrastructure.ChatMessageRepository;
import com.footballbooking.safety.application.event.UserBlockChangedEvent;
import com.footballbooking.user.infrastructure.UserRepository;

@Component
public class ChatRealtimeEventListener {

	private static final Logger log =
			LoggerFactory.getLogger(ChatRealtimeEventListener.class);

	private final ChatRealtimePublisher realtimePublisher;
	private final ChatResponseAssembler responseAssembler;
	private final ChatConversationRepository conversationRepository;
	private final ChatConversationMemberRepository memberRepository;
	private final ChatMessageRepository messageRepository;
	private final UserRepository userRepository;
	private final ChatPresenceService presenceService;
	private final ApplicationEventPublisher eventPublisher;

	public ChatRealtimeEventListener(
			ChatRealtimePublisher realtimePublisher,
			ChatResponseAssembler responseAssembler,
			ChatConversationRepository conversationRepository,
			ChatConversationMemberRepository memberRepository,
			ChatMessageRepository messageRepository,
			UserRepository userRepository,
			ChatPresenceService presenceService,
			ApplicationEventPublisher eventPublisher) {
		this.realtimePublisher = realtimePublisher;
		this.responseAssembler = responseAssembler;
		this.conversationRepository = conversationRepository;
		this.memberRepository = memberRepository;
		this.messageRepository = messageRepository;
		this.userRepository = userRepository;
		this.presenceService = presenceService;
		this.eventPublisher = eventPublisher;
	}

	@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
	@Transactional(propagation = Propagation.REQUIRES_NEW, readOnly = true)
	public void messageCreated(ChatMessageCreatedEvent event) {
		try {
			MessageResponse senderMessage = responseAssembler.message(
					messageRepository.findById(event.messageId()).orElseThrow(),
					event.senderId());
			MessageResponse recipientMessage = responseAssembler.message(
					messageRepository.findById(event.messageId()).orElseThrow(),
					event.recipientId());
			realtimePublisher.send(
					event.senderId(),
					"MESSAGE_CREATED",
					event.conversationId(),
					senderMessage);
			realtimePublisher.send(
					event.recipientId(),
					"MESSAGE_CREATED",
					event.conversationId(),
					recipientMessage);
			publishConversationUpdates(
					event.conversationId(),
					event.senderId(),
					event.recipientId());
			boolean recipientMuted = memberRepository
					.findAllByIdConversationIdOrderByIdUserId(event.conversationId())
					.stream()
					.filter(member -> member.getUserId().equals(event.recipientId()))
					.anyMatch(member -> member.getMutedAt() != null);
			if (!recipientMuted && !presenceService.isViewing(
					event.recipientId(),
					event.conversationId())) {
				String senderName = userRepository.findById(event.senderId())
						.orElseThrow()
						.getFullName();
				eventPublisher.publishEvent(new ChatNotificationRequestedEvent(
						event.recipientId(),
						event.conversationId(),
						senderName,
						event.preview()));
			}
		}
		catch (RuntimeException exception) {
			log.error(
					"Failed to publish chat event conversationId={} messageId={} senderId={} type={}",
					event.conversationId(),
					event.messageId(),
					event.senderId(),
					exception.getClass().getSimpleName());
		}
	}

	@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
	@Transactional(propagation = Propagation.REQUIRES_NEW, readOnly = true)
	public void messageUpdated(ChatMessageUpdatedEvent event) {
		try {
			String type = event.deleted() ? "MESSAGE_DELETED" : "MESSAGE_UPDATED";
			for (Long userId : new Long[] {event.firstUserId(), event.secondUserId()}) {
				MessageResponse response = responseAssembler.message(
						messageRepository.findById(event.messageId()).orElseThrow(),
						userId);
				realtimePublisher.send(
						userId,
						type,
						event.conversationId(),
						response);
			}
			publishConversationUpdates(
					event.conversationId(),
					event.firstUserId(),
					event.secondUserId());
		}
		catch (RuntimeException exception) {
			log.error(
					"Failed to publish chat update conversationId={} messageId={} type={}",
					event.conversationId(),
					event.messageId(),
					exception.getClass().getSimpleName());
		}
	}

	@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
	@Transactional(propagation = Propagation.REQUIRES_NEW, readOnly = true)
	public void readUpdated(ChatReadUpdatedEvent event) {
		try {
			ChatConversationMember member = memberRepository.findAllByIdConversationIdOrderByIdUserId(
					event.conversationId()).stream()
					.filter(candidate -> candidate.getUserId().equals(event.readerId()))
					.findFirst()
					.orElseThrow();
			ReadStateResponse response = new ReadStateResponse(
					event.conversationId(),
					event.readerId(),
					member.getLastReadMessageId(),
					member.getUnreadCount(),
					member.getLastReadAt());
			realtimePublisher.send(
					event.readerId(),
					"READ_UPDATED",
					event.conversationId(),
					response);
			realtimePublisher.send(
					event.otherUserId(),
					"READ_UPDATED",
					event.conversationId(),
					response);
		}
		catch (RuntimeException exception) {
			log.error(
					"Failed to publish chat read event conversationId={} readerId={} type={}",
					event.conversationId(),
					event.readerId(),
					exception.getClass().getSimpleName());
		}
	}

	@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
	@Transactional(propagation = Propagation.REQUIRES_NEW, readOnly = true)
	public void userBlockChanged(UserBlockChangedEvent event) {
		try {
			long firstId = Math.min(event.blockerId(), event.blockedUserId());
			long secondId = Math.max(event.blockerId(), event.blockedUserId());
			conversationRepository.findByDirectKey(firstId + ":" + secondId)
					.ifPresent(conversation -> {
						ChatBlockPayload payload = new ChatBlockPayload(
								conversation.getId(),
								event.blockerId(),
								event.blockedUserId(),
								event.blocked());
						realtimePublisher.send(
								event.blockerId(),
								"USER_BLOCKED",
								conversation.getId(),
								payload);
						realtimePublisher.send(
								event.blockedUserId(),
								"USER_BLOCKED",
								conversation.getId(),
								payload);
						publishConversationUpdates(
								conversation.getId(),
								event.blockerId(),
								event.blockedUserId());
					});
		}
		catch (RuntimeException exception) {
			log.error(
					"Failed to publish chat block event blockerId={} blockedUserId={} blocked={} type={}",
					event.blockerId(),
					event.blockedUserId(),
					event.blocked(),
					exception.getClass().getSimpleName());
		}
	}

	private void publishConversationUpdates(
			Long conversationId,
			Long firstUserId,
			Long secondUserId) {
		var conversation = conversationRepository.findById(conversationId).orElseThrow();
		for (Long userId : new Long[] {firstUserId, secondUserId}) {
			ConversationResponse response =
					responseAssembler.conversation(conversation, userId);
			realtimePublisher.send(
					userId,
					"CONVERSATION_UPDATED",
					conversationId,
					response);
		}
	}
}
