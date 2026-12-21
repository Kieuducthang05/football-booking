package com.footballbooking.auth.application;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import com.footballbooking.auth.domain.IdentityProvider;
import com.footballbooking.auth.domain.UserIdentity;
import com.footballbooking.auth.infrastructure.*;
import com.footballbooking.common.exception.BusinessException;
import com.footballbooking.config.security.CurrentUserProvider;
import com.footballbooking.user.domain.User;
import com.footballbooking.user.domain.UserRole;
import com.footballbooking.user.infrastructure.UserRepository;

class GoogleAccountLinkingTests {
	private final UserRepository users = mock(UserRepository.class);
	private final UserIdentityRepository identities = mock(UserIdentityRepository.class);
	private final RefreshTokenRepository refresh = mock(RefreshTokenRepository.class);
	private final TokenService tokens = mock(TokenService.class);
	private final PasswordEncoder passwords = mock(PasswordEncoder.class);
	private final CredentialNormalizer normalizer = mock(CredentialNormalizer.class);
	private AuthService service;
	private final ClientMetadata metadata = new ClientMetadata(null, null);

	@BeforeEach
	void setup() {
		when(passwords.encode(anyString())).thenReturn("hash");
		when(normalizer.email(anyString())).thenAnswer(call -> call.getArgument(0));
		when(normalizer.fullName(anyString())).thenAnswer(call -> call.getArgument(0));
		when(tokens.createRefreshToken()).thenReturn("refresh");
		when(tokens.hashRefreshToken(anyString())).thenReturn("hash");
		when(tokens.refreshTokenExpiry()).thenReturn(Instant.now().plusSeconds(3600));
		when(tokens.createAccessToken(any())).thenReturn("access");
		service = new AuthService(users, refresh, identities, passwords, tokens, normalizer, mock(CurrentUserProvider.class));
	}

	private User user(String email, UserRole role) {
		User user = User.createCustomer(email, null, "hash", "Existing User");
		ReflectionTestUtils.setField(user, "id", 7L);
		user.changeRole(role);
		return user;
	}

	@ParameterizedTest
	@EnumSource(value = UserRole.class, names = {"CUSTOMER", "OWNER", "ADMIN"})
	void thirdPartyEmailCannotAutoLinkAnExistingAccount(UserRole role) {
		when(users.findByEmailForUpdate("existing@example.test")).thenReturn(Optional.of(user("existing@example.test", role)));
		assertThatThrownBy(() -> service.loginWithGoogle(new GoogleUserProfile(
				"new-subject", "existing@example.test", "Google User", null, false), metadata))
				.isInstanceOfSatisfying(BusinessException.class,
						error -> assertThat(error.getCode()).isEqualTo("GOOGLE_CREDENTIAL_INVALID"));
		verify(identities, never()).saveAndFlush(any());
		verifyNoInteractions(refresh, tokens);
	}

	@Test
	void authoritativeEmailCanStillLinkAnExistingAccount() {
		when(users.findByEmailForUpdate("existing@gmail.com")).thenReturn(Optional.of(user("existing@gmail.com", UserRole.CUSTOMER)));
		var response = service.loginWithGoogle(new GoogleUserProfile("subject", "existing@gmail.com", "Google User", null, true), metadata);
		assertThat(response.user().id()).isEqualTo(7L);
		verify(identities).saveAndFlush(any(UserIdentity.class));
		verify(refresh).save(any());
	}

	@Test
	void alreadyLinkedSubjectDoesNotDependOnCurrentEmailAuthorityOrEmailMatch() {
		User user = user("original@example.test", UserRole.CUSTOMER);
		when(identities.findWithUser(IdentityProvider.GOOGLE, "linked-subject"))
				.thenReturn(Optional.of(new UserIdentity(user, IdentityProvider.GOOGLE, "linked-subject")));
		var response = service.loginWithGoogle(new GoogleUserProfile(
				"linked-subject", "changed@example.test", "Google User", null, false), metadata);
		assertThat(response.user().id()).isEqualTo(7L);
		verifyNoInteractions(users);
		verify(identities, never()).saveAndFlush(any());
	}

	@Test
	void newThirdPartyGoogleAccountStillCreatesOnlyACustomerBoundToItsSubject() {
		when(users.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
		var response = service.loginWithGoogle(new GoogleUserProfile("new-subject", "new@example.test", "New User", null, false), metadata);
		assertThat(response.user().role()).isEqualTo(UserRole.CUSTOMER);
		verify(identities).saveAndFlush(argThat(identity -> identity.getUser().getEmail().equals("new@example.test")));
	}

	@Test
	void existingLinkedBlockedAccountCannotStartASession() {
		User user = user("existing@example.test", UserRole.CUSTOMER);
		user.block();
		when(identities.findWithUser(IdentityProvider.GOOGLE, "linked-subject"))
				.thenReturn(Optional.of(new UserIdentity(user, IdentityProvider.GOOGLE, "linked-subject")));
		assertThatThrownBy(() -> service.loginWithGoogle(new GoogleUserProfile(
				"linked-subject", "existing@example.test", "Google User", null, true), metadata)).isInstanceOf(BusinessException.class);
		verifyNoInteractions(refresh, tokens);
	}
}
