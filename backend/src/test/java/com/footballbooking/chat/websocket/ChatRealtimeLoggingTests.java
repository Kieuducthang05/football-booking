package com.footballbooking.chat.websocket;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.Optional;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.support.GenericMessage;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.footballbooking.chat.application.ChatPresenceService;
import com.footballbooking.chat.application.ChatResponseAssembler;
import com.footballbooking.chat.application.event.*;
import com.footballbooking.chat.domain.ChatConversation;
import com.footballbooking.chat.domain.ChatConversationMember;
import com.footballbooking.chat.domain.ChatMessage;
import com.footballbooking.chat.infrastructure.*;
import com.footballbooking.safety.application.event.UserBlockChangedEvent;
import com.footballbooking.user.infrastructure.UserRepository;

class ChatRealtimeLoggingTests {
	@ParameterizedTest
	@ValueSource(strings = {"created", "updated", "read", "block"})
	void deliveryFailureDoesNotWritePrivatePayloadOrThrowableToLogs(String kind) {
		String privateContent = "private chat content and attachment-name.pdf";
		var failure = new MessageDeliveryException(new GenericMessage<>(privateContent), "Delivery failed");
		// Spring's actual exception representation contains the failed message payload.
		assertThat(failure.toString()).contains(privateContent);
		var publisher = mock(ChatRealtimePublisher.class);
		doThrow(failure).when(publisher).send(anyLong(), anyString(), anyLong(), any());
		var messages = mock(ChatMessageRepository.class);
		when(messages.findById(42L)).thenReturn(Optional.of(mock(ChatMessage.class)));
		var members = mock(ChatConversationMemberRepository.class);
		var member = mock(ChatConversationMember.class);
		when(member.getUserId()).thenReturn(7L);
		when(members.findAllByIdConversationIdOrderByIdUserId(21L)).thenReturn(List.of(member));
		var conversations = mock(ChatConversationRepository.class);
		var conversation = mock(ChatConversation.class);
		when(conversation.getId()).thenReturn(21L);
		when(conversations.findByDirectKey("7:8")).thenReturn(Optional.of(conversation));
		var listener = new ChatRealtimeEventListener(publisher, mock(ChatResponseAssembler.class),
				conversations, members, messages, mock(UserRepository.class),
				mock(ChatPresenceService.class), mock(ApplicationEventPublisher.class));
		Logger logger = (Logger) LoggerFactory.getLogger(ChatRealtimeEventListener.class);
		var captured = new ListAppender<ILoggingEvent>();
		captured.start();
		logger.addAppender(captured);
		try {
			switch (kind) {
				case "created" -> listener.messageCreated(new ChatMessageCreatedEvent(21L, 42L, 7L, 8L, privateContent));
				case "updated" -> listener.messageUpdated(new ChatMessageUpdatedEvent(21L, 42L, 7L, 8L, false));
				case "read" -> listener.readUpdated(new ChatReadUpdatedEvent(21L, 7L, 8L));
				case "block" -> listener.userBlockChanged(new UserBlockChangedEvent(7L, 8L, true));
				default -> throw new AssertionError(kind);
			}
			verify(publisher).send(eq(7L), anyString(), eq(21L), any());
			assertThat(captured.list).singleElement().satisfies(entry -> {
				assertThat(entry.getLevel()).isEqualTo(Level.ERROR);
				assertThat(entry.getThrowableProxy()).isNull();
				assertThat(entry.getFormattedMessage()).contains("MessageDeliveryException")
						.doesNotContain(privateContent, "attachment-name.pdf", "Delivery failed");
				assertThat(entry.getArgumentArray()).noneMatch(Throwable.class::isInstance);
			});
		}
		finally {
			logger.detachAppender(captured);
			captured.stop();
		}
	}
}
