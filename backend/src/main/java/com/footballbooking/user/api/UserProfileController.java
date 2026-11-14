package com.footballbooking.user.api;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.footballbooking.user.application.UserProfileService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/users/me")
public class UserProfileController {

	private final UserProfileService userProfileService;

	public UserProfileController(UserProfileService userProfileService) {
		this.userProfileService = userProfileService;
	}

	@GetMapping
	public ProfileResponse getProfile() {
		return userProfileService.getProfile();
	}

	@PatchMapping
	public ProfileResponse updateProfile(@Valid @RequestBody UpdateProfileRequest request) {
		return userProfileService.updateProfile(request);
	}

	@PatchMapping("/password")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public ResponseEntity<Void> changePassword(@Valid @RequestBody ChangePasswordRequest request) {
		userProfileService.changePassword(request);
		return ResponseEntity.noContent().build();
	}

	@DeleteMapping
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public ResponseEntity<Void> deleteAccount(@Valid @RequestBody DeleteAccountRequest request) {
		userProfileService.deleteAccount(request);
		return ResponseEntity.noContent().build();
	}
}
