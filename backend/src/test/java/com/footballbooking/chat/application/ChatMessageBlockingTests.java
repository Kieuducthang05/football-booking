package com.footballbooking.chat.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

import com.footballbooking.chat.api.UpdateMessageRequest;
import com.footballbooking.chat.application.event.ChatMessageUpdatedEvent;
import com.footballbooking.chat.domain.ChatConversation;
import com.footballbooking.chat.domain.ChatConversationMember;
import com.footballbooking.chat.domain.ChatMessage;
import com.footballbooking.chat.domain.MessageStatus;
import com.footballbooking.chat.domain.MessageType;
import com.footballbooking.chat.infrastructure.ChatConversationMemberRepository;
import com.footballbooking.chat.infrastructure.ChatConversationRepository;
import com.footballbooking.chat.infrastructure.ChatMessageAttachmentRepository;
import com.footballbooking.chat.infrastructure.ChatMessageRepository;
import com.footballbooking.common.exception.BusinessException;
import com.footballbooking.common.ratelimit.ActivityRateLimitService;
import com.footballbooking.config.security.CurrentUserProvider;
import com.footballbooking.file.application.StoredFileService;
import com.footballbooking.safety.application.UserBlockService;
import com.footballbooking.safety.infrastructure.UserBlockRepository;
import com.footballbooking.user.domain.User;
import com.footballbooking.user.infrastructure.UserRepository;

class ChatMessageBlockingTests {

	private final Instant now = Instant.parse("2026-12-25T00:00:00Z");
	private final ChatMessageRepository messages = mock(ChatMessageRepository.class);
	private final ChatConversationRepository conversations = mock(ChatConversationRepository.class);
	private final ChatConversationMemberRepository members = mock(ChatConversationMemberRepository.class);
	private final UserRepository users = mock(UserRepository.class);
	private final UserBlockRepository blocks = mock(UserBlockRepository.class);
	private final CurrentUserProvider current = mock(CurrentUserProvider.class);
	private final ApplicationEventPublisher publisher = mock(ApplicationEventPublisher.class);
	private final ChatProperties properties = mock(ChatProperties.class);
	private final ChatMessage message = ChatMessage.create(
			7L, 1L, UUID.randomUUID(), MessageType.TEXT, "original", now.minusSeconds(60));
	private final ChatMessageService service;

	ChatMessageBlockingTests() {
		when(current.requireUserId()).thenReturn(1L);
		User user = mock(User.class);
		when(user.isActive()).thenReturn(true);
		when(users.findById(1L)).thenReturn(Optional.of(user));
		ReflectionTestUtils.setField(message, "id", 42L);
		when(messages.findByIdForUpdate(42L)).thenReturn(Optional.of(message));
		when(conversations.findOwnedByIdForUpdate(7L, 1L))
				.thenReturn(Optional.of(mock(ChatConversation.class)));
		when(members.findAllByIdConversationIdOrderByIdUserId(7L)).thenReturn(List.of(
				ChatConversationMember.join(7L, 1L, now), ChatConversationMember.join(7L, 2L, now)));
		when(properties.editWindow()).thenReturn(Duration.ofMinutes(15));
		when(properties.messageMaxLength()).thenReturn(4000);
		UserBlockService blockService = new UserBlockService(blocks, users, current, publisher);
		ChatAccessService access = new ChatAccessService(conversations, members, users, blockService);
		service = new ChatMessageService(messages, mock(ChatMessageAttachmentRepository.class),
				conversations, members, users, mock(StoredFileService.class), access,
				mock(ChatResponseAssembler.class), properties, current,
				mock(ActivityRateLimitService.class), publisher, Clock.fixed(now, ZoneOffset.UTC),
				mock(ChatMetrics.class));
	}

	@Test
	void blockedRelationshipCannotDeliverNewContentByEditingAnExistingMessage() {
		when(blocks.existsInEitherDirection(1L, 2L)).thenReturn(true);

		assertThatThrownBy(() -> service.update(42L, new UpdateMessageRequest("replacement")))
				.isInstanceOfSatisfying(BusinessException.class,
						error -> assertThat(error.getCode()).isEqualTo("USER_INTERACTION_BLOCKED"));
		assertThat(message.getContent()).isEqualTo("original");
		verify(messages, never()).saveAndFlush(any());
		verifyNoInteractions(publisher);
	}

	@Test
	void unblockedRelationshipStillAllowsAnOwnedMessageEdit() {
		service.update(42L, new UpdateMessageRequest("replacement"));

		assertThat(message.getContent()).isEqualTo("replacement");
		verify(messages).saveAndFlush(message);
		verify(publisher).publishEvent(any(ChatMessageUpdatedEvent.class));
	}

	@Test
	void blockingDoesNotPreventWithdrawalOfExistingOwnedContent() {
		when(blocks.existsInEitherDirection(1L, 2L)).thenReturn(true);

		service.delete(42L);

		assertThat(message.getStatus()).isEqualTo(MessageStatus.DELETED_FOR_EVERYONE);
		verify(messages).saveAndFlush(message);
		verify(publisher).publishEvent(any(ChatMessageUpdatedEvent.class));
	}
}
