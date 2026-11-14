package com.footballbooking.user.application;

import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import com.footballbooking.auth.application.GoogleCredentialVerifier;
import com.footballbooking.auth.domain.IdentityProvider;
import com.footballbooking.auth.infrastructure.UserIdentityRepository;
import com.footballbooking.common.exception.BusinessException;
import com.footballbooking.common.ratelimit.ActivityRateLimitAction;
import com.footballbooking.common.ratelimit.ActivityRateLimitService;
import com.footballbooking.user.api.DeleteAccountRequest;
import com.footballbooking.user.domain.User;

@Service
public class AccountReauthenticationService {
	private final PasswordEncoder passwords;
	private final GoogleCredentialVerifier google;
	private final UserIdentityRepository identities;
	private final ActivityRateLimitService limits;

	public AccountReauthenticationService(PasswordEncoder passwords, GoogleCredentialVerifier google,
			UserIdentityRepository identities, ActivityRateLimitService limits) {
		this.passwords = passwords;
		this.google = google;
		this.identities = identities;
		this.limits = limits;
	}

	public void checkAttempts(User user) {
		limits.check(ActivityRateLimitAction.ACCOUNT_SECURITY, user.getId());
	}

	public void verify(User user, DeleteAccountRequest request) {
		checkAttempts(user);
		if (request == null) throw invalid();
		boolean password = request.currentPassword() != null && !request.currentPassword().isBlank();
		boolean credential = request.googleCredential() != null && !request.googleCredential().isBlank();
		if (password == credential) throw invalid();
		if (password) {
			if (request.currentPassword().length() > 128
					|| request.currentPassword().getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72
					|| !passwords.matches(request.currentPassword(), user.getPasswordHash())) throw invalid();
			return;
		}
		if (request.googleCredential().length() > 8192) throw invalid();
		var profile = google.verify(request.googleCredential());
		var identity = identities.findWithUser(IdentityProvider.GOOGLE, profile.subject())
				.orElseThrow(AccountReauthenticationService::invalid);
		if (!user.getId().equals(identity.getUser().getId())) throw invalid();
	}

	private static BusinessException invalid() {
		return new BusinessException("ACCOUNT_REAUTHENTICATION_FAILED",
				"Account confirmation failed", HttpStatus.FORBIDDEN);
	}
}
