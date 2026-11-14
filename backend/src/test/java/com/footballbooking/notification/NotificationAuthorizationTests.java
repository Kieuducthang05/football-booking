package com.footballbooking.notification;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
import java.time.Clock;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import com.footballbooking.config.security.CurrentUserProvider;
import com.footballbooking.notification.application.NotificationService;
import com.footballbooking.notification.infrastructure.NotificationRepository;
import com.footballbooking.user.infrastructure.UserRepository;
import com.footballbooking.common.exception.ResourceNotFoundException;
import com.footballbooking.common.exception.BusinessException;

class NotificationAuthorizationTests {
	final NotificationRepository repository = mock(NotificationRepository.class);
	final CurrentUserProvider current = mock(CurrentUserProvider.class);
	final NotificationService service = new NotificationService(repository, mock(UserRepository.class),
			current, mock(ApplicationEventPublisher.class), Clock.systemUTC());
	NotificationAuthorizationTests() { when(current.requireUserId()).thenReturn(7L); }

	@Test void listsOnlyCurrentUsersNotifications() {
		when(repository.findAllByUserId(eq(7L), any())).thenReturn(Page.empty());
		service.list(false, 0, 20);
		verify(repository).findAllByUserId(eq(7L), any());
		verifyNoMoreInteractions(repository);
	}
	@Test void unreadListAndCountAreScopedToCurrentUser() {
		when(repository.findAllByUserIdAndReadAtIsNull(eq(7L), any())).thenReturn(Page.empty());
		service.list(true, 0, 20);
		service.unreadCount();
		verify(repository).findAllByUserIdAndReadAtIsNull(eq(7L), any());
		verify(repository).countByUserIdAndReadAtIsNull(7L);
		verifyNoMoreInteractions(repository);
	}
	@Test void cannotMarkAnotherUsersNotificationRead() {
		when(repository.findOwnedByIdForUpdate(42L, 7L)).thenReturn(Optional.empty());
		assertThatThrownBy(() -> service.markRead(42L)).isInstanceOf(ResourceNotFoundException.class);
		verify(repository).findOwnedByIdForUpdate(42L, 7L);
		verifyNoMoreInteractions(repository);
	}
	@Test void bulkReadIsScopedToCurrentUser() {
		service.markAllRead();
		verify(repository).markAllRead(eq(7L), any());
		verifyNoMoreInteractions(repository);
	}
	@Test void invalidPaginationCannotReachRepository() {
		assertThatThrownBy(() -> service.list(false, 0, 101)).isInstanceOf(BusinessException.class);
		assertThatThrownBy(() -> service.list(false, -1, 20)).isInstanceOf(BusinessException.class);
		assertThatThrownBy(() -> service.list(false, Integer.MAX_VALUE, 100)).isInstanceOf(BusinessException.class);
		verifyNoInteractions(repository);
	}
}
