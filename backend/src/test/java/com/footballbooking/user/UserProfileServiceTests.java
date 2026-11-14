package com.footballbooking.user;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.footballbooking.auth.application.CredentialNormalizer;
import com.footballbooking.auth.infrastructure.RefreshTokenRepository;
import com.footballbooking.config.security.CurrentUserProvider;
import com.footballbooking.file.application.StoredFileService;
import com.footballbooking.file.domain.StoredFilePurpose;
import com.footballbooking.user.api.UpdateProfileRequest;
import com.footballbooking.user.application.UserProfileService;
import com.footballbooking.user.domain.User;
import com.footballbooking.user.infrastructure.UserRepository;

class UserProfileServiceTests {

	private static final Instant NOW = Instant.parse("2026-10-01T00:00:00Z");

	@Test
	void oversizedCurrentPasswordCannotChangeCredentials() {
		Fixture fixture = fixture(null);
		var request = new com.footballbooking.user.api.ChangePasswordRequest("a".repeat(73), "NewPassword123");
		org.assertj.core.api.Assertions.assertThatThrownBy(() -> fixture.service().changePassword(request))
				.isInstanceOf(com.footballbooking.common.exception.BusinessException.class);
		verify(fixture.reauthentication()).checkAttempts(fixture.user());
		org.mockito.Mockito.verify(fixture.user(), org.mockito.Mockito.never()).changePassword(org.mockito.ArgumentMatchers.any());
		org.mockito.Mockito.verifyNoInteractions(fixture.tokens());
	}

	@Test
	void failedConfirmationDoesNotDeleteOrRetireAnything() {
		Fixture fixture = fixture("/api/public/avatars/42");
		var request = new com.footballbooking.user.api.DeleteAccountRequest("wrong", null);
		org.mockito.Mockito.doThrow(new com.footballbooking.common.exception.BusinessException("DENIED", "Denied"))
				.when(fixture.reauthentication()).verify(fixture.user(), request);
		org.assertj.core.api.Assertions.assertThatThrownBy(() -> fixture.service().deleteAccount(request))
				.isInstanceOf(com.footballbooking.common.exception.BusinessException.class);
		org.mockito.Mockito.verify(fixture.user(), org.mockito.Mockito.never()).softDelete(org.mockito.ArgumentMatchers.any());
		org.mockito.Mockito.verifyNoInteractions(fixture.storedFileService(), fixture.tokens());
	}

	@Test
	void replacingAStoredAvatarRetiresThePreviousPublicFile() {
		Fixture fixture = fixture("/api/public/avatars/41");
		UpdateProfileRequest request = new UpdateProfileRequest();
		request.setAvatarUrl("https://cdn.example.com/new-avatar.png");

		fixture.service().updateProfile(request);

		verify(fixture.storedFileService()).retireAttachedFile(
				41L, 7L, StoredFilePurpose.AVATAR);
	}

	@Test
	void deletingAnAccountClearsAndRetiresItsStoredAvatar() {
		Fixture fixture = fixture("/api/public/avatars/42");

		fixture.service().deleteAccount(new com.footballbooking.user.api.DeleteAccountRequest("password", null));

		verify(fixture.user()).updateProfile("Customer", "+84901234567", null);
		verify(fixture.user()).softDelete(NOW);
		verify(fixture.storedFileService()).retireAttachedFile(
				42L, 7L, StoredFilePurpose.AVATAR);
	}

	private Fixture fixture(String avatarUrl) {
		UserRepository userRepository = mock(UserRepository.class);
		RefreshTokenRepository refreshTokenRepository = mock(RefreshTokenRepository.class);
		CurrentUserProvider currentUserProvider = mock(CurrentUserProvider.class);
		StoredFileService storedFileService = mock(StoredFileService.class);
		var reauthentication = mock(com.footballbooking.user.application.AccountReauthenticationService.class);
		User user = mock(User.class);
		when(currentUserProvider.requireUserId()).thenReturn(7L);
		when(userRepository.findById(7L)).thenReturn(Optional.of(user));
		when(userRepository.saveAndFlush(user)).thenReturn(user);
		when(user.isActive()).thenReturn(true);
		when(user.getId()).thenReturn(7L);
		when(user.getFullName()).thenReturn("Customer");
		when(user.getPhone()).thenReturn("+84901234567");
		when(user.getAvatarUrl()).thenReturn(avatarUrl);
		UserProfileService service = new UserProfileService(
				userRepository,
				refreshTokenRepository,
				currentUserProvider,
				mock(CredentialNormalizer.class),
				mock(PasswordEncoder.class),
				storedFileService,
				Clock.fixed(NOW, ZoneOffset.UTC), reauthentication);
		return new Fixture(service, user, storedFileService, reauthentication, refreshTokenRepository);
	}

	private record Fixture(
			UserProfileService service,
			User user,
			StoredFileService storedFileService,
			com.footballbooking.user.application.AccountReauthenticationService reauthentication,
			RefreshTokenRepository tokens) {
	}
}
