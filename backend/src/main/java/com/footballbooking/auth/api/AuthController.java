package com.footballbooking.auth.api;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.footballbooking.common.exception.BusinessException;
import com.footballbooking.auth.application.AuthService;
import com.footballbooking.auth.application.ClientMetadata;
import com.footballbooking.auth.application.GoogleAuthService;
import com.footballbooking.auth.application.PasswordResetService;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

	private static final Logger log = LoggerFactory.getLogger(AuthController.class);

	private final AuthService authService;
	private final GoogleAuthService googleAuthService;
	private final PasswordResetService passwordResetService;

	public AuthController(
			AuthService authService,
			GoogleAuthService googleAuthService,
			PasswordResetService passwordResetService) {
		this.authService = authService;
		this.googleAuthService = googleAuthService;
		this.passwordResetService = passwordResetService;
	}

	@PostMapping("/register")
	@ResponseStatus(HttpStatus.CREATED)
	public ResponseEntity<UserResponse> register(@Valid @RequestBody RegisterRequest request) {
		return ResponseEntity.status(HttpStatus.CREATED).body(authService.register(request));
	}

	@PostMapping("/login")
	public AuthResponse login(@Valid @RequestBody LoginRequest request, HttpServletRequest servletRequest) {
		return authService.login(request, metadata(servletRequest));
	}

	@PostMapping("/google")
	public AuthResponse googleLogin(
			@Valid @RequestBody GoogleLoginRequest request,
			HttpServletRequest servletRequest) {
		return googleAuthService.login(request, metadata(servletRequest));
	}

	@PostMapping("/forgot-password")
	@ResponseStatus(HttpStatus.ACCEPTED)
	public MessageResponse forgotPassword(@Valid @RequestBody ForgotPasswordRequest request) {
		try {
			return new MessageResponse(passwordResetService.requestCode(request));
		}
		catch (BusinessException exception) {
			if (!"EMAIL_DELIVERY_UNAVAILABLE".equals(exception.getCode())) {
				throw exception;
			}
			// Catch outside the service transaction so failed delivery still rolls back issuance.
			log.warn("Password reset email delivery unavailable");
			return new MessageResponse(PasswordResetService.GENERIC_RESPONSE);
		}
	}

	@PostMapping("/reset-password")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public ResponseEntity<Void> resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
		passwordResetService.resetPassword(request);
		return ResponseEntity.noContent().build();
	}

	@PostMapping("/refresh-token")
	public AuthResponse refresh(
			@Valid @RequestBody RefreshTokenRequest request,
			HttpServletRequest servletRequest) {
		return authService.refresh(request.refreshToken(), metadata(servletRequest));
	}

	@PostMapping("/logout")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public ResponseEntity<Void> logout(@Valid @RequestBody RefreshTokenRequest request) {
		authService.logout(request.refreshToken());
		return ResponseEntity.noContent().build();
	}

	@GetMapping("/me")
	public UserResponse me() {
		return authService.currentUser();
	}

	private ClientMetadata metadata(HttpServletRequest request) {
		return new ClientMetadata(request.getRemoteAddr(), request.getHeader("User-Agent"));
	}
}
