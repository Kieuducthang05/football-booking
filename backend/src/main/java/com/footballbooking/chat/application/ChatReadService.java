package com.footballbooking.chat.application;

import java.time.Clock;
import java.util.List;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.footballbooking.chat.api.MarkConversationReadRequest;
import com.footballbooking.chat.api.ReadStateResponse;
import com.footballbooking.chat.application.event.ChatReadUpdatedEvent;
import com.footballbooking.chat.domain.ChatConversationMember;
import com.footballbooking.chat.domain.ChatMessage;
import com.footballbooking.chat.infrastructure.ChatConversationMemberRepository;
import com.footballbooking.chat.infrastructure.ChatConversationRepository;
import com.footballbooking.chat.infrastructure.ChatMessageRepository;
import com.footballbooking.common.exception.ResourceNotFoundException;
import com.footballbooking.config.security.CurrentUserProvider;

@Service
public class ChatReadService {

	private final ChatConversationRepository conversationRepository;
	private final ChatConversationMemberRepository memberRepository;
	private final ChatMessageRepository messageRepository;
	private final ChatAccessService accessService;
	private final CurrentUserProvider currentUserProvider;
	private final ApplicationEventPublisher eventPublisher;
	private final Clock clock;

	public ChatReadService(
			ChatConversationRepository conversationRepository,
			ChatConversationMemberRepository memberRepository,
			ChatMessageRepository messageRepository,
			ChatAccessService accessService,
			CurrentUserProvider currentUserProvider,
			ApplicationEventPublisher eventPublisher,
			Clock clock) {
		this.conversationRepository = conversationRepository;
		this.memberRepository = memberRepository;
		this.messageRepository = messageRepository;
		this.accessService = accessService;
		this.currentUserProvider = currentUserProvider;
		this.eventPublisher = eventPublisher;
		this.clock = clock;
	}

	@Transactional
	public ReadStateResponse markRead(
			Long conversationId,
			MarkConversationReadRequest request) {
		Long userId = currentUserProvider.requireUserId();
		accessService.requireActiveUser(userId);
		conversationRepository.findOwnedByIdForUpdate(conversationId, userId)
				.orElseThrow(() -> new ResourceNotFoundException("Conversation not found"));
		List<ChatConversationMember> members = memberRepository.findAllForUpdate(conversationId);
		ChatConversationMember mine = members.stream()
				.filter(member -> member.getUserId().equals(userId))
				.findFirst()
				.orElseThrow(() -> new ResourceNotFoundException("Conversation not found"));
		Long requestedMessageId = request == null ? null : request.lastReadMessageId();
		ChatMessage target = requestedMessageId == null
				? messageRepository.findFirstByConversationIdOrderByCreatedAtDescIdDesc(
						conversationId).orElse(null)
				: messageRepository.findById(requestedMessageId)
						.filter(message -> message.getConversationId().equals(conversationId))
						.orElseThrow(() -> new ResourceNotFoundException(
								"Message not found in this conversation"));
		if (target == null) {
			mine.clearUnread();
			memberRepository.saveAndFlush(mine);
			return response(conversationId, mine);
		}
		int remainingUnread = messageRepository.countUnreadAfter(
				conversationId,
				userId,
				target.getId());
		boolean changed = mine.markRead(
				target.getId(),
				remainingUnread,
				clock.instant());
		if (changed) {
			memberRepository.saveAndFlush(mine);
			Long otherId = accessService.otherUserId(members, userId);
			eventPublisher.publishEvent(new ChatReadUpdatedEvent(
					conversationId,
					userId,
					otherId));
		}
		return response(conversationId, mine);
	}

	private ReadStateResponse response(
			Long conversationId,
			ChatConversationMember member) {
		return new ReadStateResponse(
				conversationId,
				member.getUserId(),
				member.getLastReadMessageId(),
				member.getUnreadCount(),
				member.getLastReadAt());
	}
}
