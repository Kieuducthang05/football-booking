package com.footballbooking.auth.application;

import org.springframework.stereotype.Service;

import com.footballbooking.auth.api.AuthResponse;
import com.footballbooking.auth.api.GoogleLoginRequest;

@Service
public class GoogleAuthService {

	private final GoogleCredentialVerifier credentialVerifier;
	private final AuthService authService;

	public GoogleAuthService(GoogleCredentialVerifier credentialVerifier, AuthService authService) {
		this.credentialVerifier = credentialVerifier;
		this.authService = authService;
	}

	public AuthResponse login(GoogleLoginRequest request, ClientMetadata metadata) {
		GoogleUserProfile profile = credentialVerifier.verify(request.credential());
		return authService.loginWithGoogle(profile, metadata);
	}
}
