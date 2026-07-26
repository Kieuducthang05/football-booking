package com.footballbooking.auth.application;

public interface GoogleCredentialVerifier {

	GoogleUserProfile verify(String credential);
}
