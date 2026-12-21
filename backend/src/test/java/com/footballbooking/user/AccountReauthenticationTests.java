package com.footballbooking.user;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.security.crypto.password.PasswordEncoder;
import com.footballbooking.auth.application.GoogleCredentialVerifier;
import com.footballbooking.auth.application.GoogleUserProfile;
import com.footballbooking.auth.domain.IdentityProvider;
import com.footballbooking.auth.domain.UserIdentity;
import com.footballbooking.auth.infrastructure.UserIdentityRepository;
import com.footballbooking.common.exception.BusinessException;
import com.footballbooking.common.ratelimit.*;
import com.footballbooking.user.api.DeleteAccountRequest;
import com.footballbooking.user.application.AccountReauthenticationService;
import com.footballbooking.user.domain.User;

class AccountReauthenticationTests {
	final PasswordEncoder passwords = mock(PasswordEncoder.class);
	final GoogleCredentialVerifier google = mock(GoogleCredentialVerifier.class);
	final UserIdentityRepository identities = mock(UserIdentityRepository.class);
	final ActivityRateLimitService limits = mock(ActivityRateLimitService.class);
	final User user = mock(User.class);
	final AccountReauthenticationService service = new AccountReauthenticationService(passwords, google, identities, limits);

	AccountReauthenticationTests() {
		when(user.getId()).thenReturn(7L);
		when(user.getPasswordHash()).thenReturn("hash");
	}

	@Test void acceptsCurrentPasswordAndConsumesQuota() {
		when(passwords.matches("correct", "hash")).thenReturn(true);
		service.verify(user, new DeleteAccountRequest("correct", null));
		verify(limits).check(ActivityRateLimitAction.ACCOUNT_SECURITY, 7L);
		verifyNoInteractions(google, identities);
	}
	@Test void rejectsIncorrectPassword() {
		assertThatThrownBy(() -> service.verify(user, new DeleteAccountRequest("wrong", null)))
				.isInstanceOf(BusinessException.class);
		verifyNoInteractions(google, identities);
	}
	@Test void rejectsMissingOrAmbiguousProof() {
		for (var request : new DeleteAccountRequest[]{null, new DeleteAccountRequest(null, null),
				new DeleteAccountRequest("password", "credential")}) {
			assertThatThrownBy(() -> service.verify(user, request)).isInstanceOf(BusinessException.class);
		}
		verifyNoInteractions(passwords, google, identities);
	}
	@Test void rejectsOversizedProofBeforeExpensiveVerification() {
		assertThatThrownBy(() -> service.verify(user, new DeleteAccountRequest("x".repeat(73), null)))
				.isInstanceOf(BusinessException.class);
		assertThatThrownBy(() -> service.verify(user, new DeleteAccountRequest(null, "x".repeat(8193))))
				.isInstanceOf(BusinessException.class);
		verifyNoInteractions(passwords, google, identities);
	}
	@ParameterizedTest @CsvSource({"7,true", "8,false"})
	void googleProofMustBelongToCurrentUser(long identityUserId, boolean accepted) {
		when(google.verify("credential")).thenReturn(new GoogleUserProfile("subject", "same@example.com", "Name", null, false));
		User identityUser = mock(User.class);
		when(identityUser.getId()).thenReturn(identityUserId);
		when(identities.findWithUser(IdentityProvider.GOOGLE, "subject"))
				.thenReturn(Optional.of(new UserIdentity(identityUser, IdentityProvider.GOOGLE, "subject")));
		if (accepted) service.verify(user, new DeleteAccountRequest(null, "credential"));
		else assertThatThrownBy(() -> service.verify(user, new DeleteAccountRequest(null, "credential")))
				.isInstanceOf(BusinessException.class);
		verifyNoInteractions(passwords);
	}
	@Test void doesNotLinkAnUnknownGoogleIdentityByEmail() {
		when(google.verify("credential")).thenReturn(new GoogleUserProfile("new-subject", "same@example.com", "Name", null, false));
		assertThatThrownBy(() -> service.verify(user, new DeleteAccountRequest(null, "credential")))
				.isInstanceOf(BusinessException.class);
		verify(identities, never()).save(any());
	}
	@Test void invalidGoogleCredentialCannotReachIdentityLookup() {
		when(google.verify("invalid")).thenThrow(new BusinessException("INVALID", "Invalid"));
		assertThatThrownBy(() -> service.verify(user, new DeleteAccountRequest(null, "invalid")))
				.isInstanceOf(BusinessException.class);
		verifyNoInteractions(identities);
	}
	@Test void rateLimitRejectsBeforeCredentialChecks() {
		doThrow(new ActivityRateLimitExceededException(60)).when(limits).check(ActivityRateLimitAction.ACCOUNT_SECURITY, 7L);
		assertThatThrownBy(() -> service.verify(user, new DeleteAccountRequest("password", null)))
				.isInstanceOf(ActivityRateLimitExceededException.class);
		verifyNoInteractions(passwords, google, identities);
	}
	@Test void diagnosticStringDoesNotContainProofs() {
		assertThat(new DeleteAccountRequest("secret-password", "secret-google-token").toString())
				.doesNotContain("secret-password", "secret-google-token");
	}
}
