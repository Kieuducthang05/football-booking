package com.footballbooking.community;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import com.footballbooking.community.application.event.PostCommentedEvent;
import com.footballbooking.config.security.CurrentUserProvider;
import com.footballbooking.notification.application.NotificationService;
import com.footballbooking.notification.domain.Notification;
import com.footballbooking.notification.domain.NotificationType;
import com.footballbooking.notification.infrastructure.NotificationRepository;
import com.footballbooking.user.domain.User;
import com.footballbooking.user.infrastructure.UserRepository;

@ExtendWith(MockitoExtension.class)
class CommunityNotificationServiceTests {

	@Mock
	private NotificationRepository notificationRepository;

	@Mock
	private UserRepository userRepository;

	@Mock
	private CurrentUserProvider currentUserProvider;

	@Mock
	private ApplicationEventPublisher eventPublisher;

	private NotificationService notificationService;

	@BeforeEach
	void setUp() {
		notificationService = new NotificationService(
				notificationRepository,
				userRepository,
				currentUserProvider,
				eventPublisher,
				Clock.systemUTC());
	}

	@Test
	void socialNotificationIsPersistedInAppWithoutPublishingEmailDeliveryEvent() {
		User recipient = User.createCustomer(
				"recipient@example.com",
				null,
				"password-hash",
				"Recipient");
		when(userRepository.findById(20L)).thenReturn(Optional.of(recipient));
		when(notificationRepository.saveAndFlush(any(Notification.class)))
				.thenAnswer(invocation -> invocation.getArgument(0));

		notificationService.onPostCommented(new PostCommentedEvent(
				10L, "Actor", 20L, 30L, 40L));

		ArgumentCaptor<Notification> notification = ArgumentCaptor.forClass(Notification.class);
		verify(notificationRepository).saveAndFlush(notification.capture());
		assertThat(notification.getValue().getType()).isEqualTo(NotificationType.POST_COMMENTED);
		assertThat(notification.getValue().getReferenceType()).isEqualTo("COMMUNITY_POST");
		assertThat(notification.getValue().getReferenceId()).isEqualTo(30L);
		verify(eventPublisher, never()).publishEvent(any());
	}

	@Test
	void selfInteractionDoesNotPersistOrPublishNotification() {
		notificationService.onPostCommented(new PostCommentedEvent(
				10L, "Actor", 10L, 30L, 40L));

		verify(notificationRepository, never()).saveAndFlush(any());
		verify(eventPublisher, never()).publishEvent(any());
	}
}
