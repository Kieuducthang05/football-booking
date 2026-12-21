package com.footballbooking.auth.application;

import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.footballbooking.auth.api.AuthResponse;
import com.footballbooking.auth.api.LoginRequest;
import com.footballbooking.auth.api.RegisterRequest;
import com.footballbooking.auth.api.UserResponse;
import com.footballbooking.auth.domain.RefreshToken;
import com.footballbooking.auth.domain.IdentityProvider;
import com.footballbooking.auth.domain.UserIdentity;
import com.footballbooking.auth.infrastructure.RefreshTokenRepository;
import com.footballbooking.auth.infrastructure.UserIdentityRepository;
import com.footballbooking.common.exception.BusinessException;
import com.footballbooking.config.security.CurrentUserProvider;
import com.footballbooking.user.domain.User;
import com.footballbooking.user.infrastructure.UserRepository;

@Service
public class AuthService {

	private final UserRepository userRepository;
	private final RefreshTokenRepository refreshTokenRepository;
	private final UserIdentityRepository userIdentityRepository;
	private final PasswordEncoder passwordEncoder;
	private final TokenService tokenService;
	private final CredentialNormalizer normalizer;
	private final CurrentUserProvider currentUserProvider;
	private final String dummyPasswordHash;

	public AuthService(
			UserRepository userRepository,
			RefreshTokenRepository refreshTokenRepository,
			UserIdentityRepository userIdentityRepository,
			PasswordEncoder passwordEncoder,
			TokenService tokenService,
			CredentialNormalizer normalizer,
			CurrentUserProvider currentUserProvider) {
		this.userRepository = userRepository;
		this.refreshTokenRepository = refreshTokenRepository;
		this.userIdentityRepository = userIdentityRepository;
		this.passwordEncoder = passwordEncoder;
		this.tokenService = tokenService;
		this.normalizer = normalizer;
		this.currentUserProvider = currentUserProvider;
		this.dummyPasswordHash = passwordEncoder.encode(UUID.randomUUID().toString());
	}

	@Transactional
	public UserResponse register(RegisterRequest request) {
		validateBcryptLength(request.password());
		String email = normalizer.email(request.email());
		String phone = normalizer.phone(request.phone());

		if (userRepository.existsByEmail(email)) {
			throw conflict("EMAIL_ALREADY_EXISTS", "Email is already registered");
		}
		if (phone != null && userRepository.existsByPhone(phone)) {
			throw conflict("PHONE_ALREADY_EXISTS", "Phone is already registered");
		}

		User user = User.createCustomer(
				email,
				phone,
				passwordEncoder.encode(request.password()),
				normalizer.fullName(request.fullName()));
		try {
			return UserResponse.from(userRepository.saveAndFlush(user));
		}
		catch (DataIntegrityViolationException exception) {
			throw uniqueConstraintException(exception);
		}
	}

	@Transactional
	public AuthResponse login(LoginRequest request, ClientMetadata metadata) {
		String email = normalizer.email(request.email());
		Optional<User> candidate = userRepository.findByEmail(email);
		if (candidate.isEmpty()) {
			passwordEncoder.matches(request.password(), dummyPasswordHash);
			throw invalidCredentials();
		}

		User user = candidate.get();
		boolean passwordMatches = passwordEncoder.matches(request.password(), user.getPasswordHash());
		if (!passwordMatches || !user.isActive()) {
			throw invalidCredentials();
		}

		return createSession(user, UUID.randomUUID(), metadata);
	}

	@Transactional
	public AuthResponse loginWithGoogle(GoogleUserProfile profile, ClientMetadata metadata) {
		Optional<UserIdentity> existingIdentity =
				userIdentityRepository.findWithUser(IdentityProvider.GOOGLE, profile.subject());
		if (existingIdentity.isPresent()) {
			User user = existingIdentity.get().getUser();
			if (!user.isActive()) {
				throw invalidGoogleCredential();
			}
			return createSession(user, UUID.randomUUID(), metadata);
		}

		String email = normalizer.email(profile.email());
		User user = userRepository.findByEmailForUpdate(email).orElse(null);
		if (user != null) {
			// A verified third-party email alone does not prove current mailbox ownership.
			if (!profile.emailAuthoritative() || !user.isActive()
					|| userIdentityRepository.existsByUserIdAndProvider(
							user.getId(), IdentityProvider.GOOGLE)) {
				throw invalidGoogleCredential();
			}
		}
		else {
			String fullName = normalizeGoogleName(profile.fullName(), email);
			user = User.createCustomer(
					email,
					null,
					passwordEncoder.encode(UUID.randomUUID().toString()),
					fullName);
			if (profile.avatarUrl() != null) {
				user.updateProfile(fullName, null, profile.avatarUrl());
			}
			try {
				user = userRepository.saveAndFlush(user);
			}
			catch (DataIntegrityViolationException exception) {
				throw conflict(
						"GOOGLE_ACCOUNT_CONFLICT",
						"Google account could not be linked; please try again");
			}
		}

		try {
			userIdentityRepository.saveAndFlush(
					new UserIdentity(user, IdentityProvider.GOOGLE, profile.subject()));
		}
		catch (DataIntegrityViolationException exception) {
			throw conflict(
					"GOOGLE_ACCOUNT_CONFLICT",
					"Google account could not be linked; please try again");
		}
		return createSession(user, UUID.randomUUID(), metadata);
	}

	@Transactional(noRollbackFor = InvalidRefreshTokenException.class)
	public AuthResponse refresh(String rawToken, ClientMetadata metadata) {
		String tokenHash = tokenService.hashRefreshToken(rawToken);
		RefreshToken current = refreshTokenRepository.findByTokenHashForUpdate(tokenHash)
				.orElseThrow(InvalidRefreshTokenException::new);

		if (current.isRevoked()) {
			if (current.wasReplaced()) {
				refreshTokenRepository.revokeFamily(current.getFamilyId(), tokenService.now());
			}
			throw new InvalidRefreshTokenException();
		}
		if (current.isExpired(tokenService.now())) {
			throw new InvalidRefreshTokenException();
		}

		User user = current.getUser();
		if (current.getAuthVersion() != user.getAuthVersion()) {
			refreshTokenRepository.revokeFamily(current.getFamilyId(), tokenService.now());
			throw new InvalidRefreshTokenException();
		}
		if (!user.isActive()) {
			refreshTokenRepository.revokeAllForUser(user.getId(), tokenService.now());
			throw new InvalidRefreshTokenException();
		}

		String newRawToken = tokenService.createRefreshToken();
		RefreshToken replacement = new RefreshToken(
				user,
				tokenService.hashRefreshToken(newRawToken),
				current.getFamilyId(),
				tokenService.refreshTokenExpiry(),
				metadata.ipAddress(),
				metadata.userAgent());
		refreshTokenRepository.saveAndFlush(replacement);
		current.replaceWith(replacement, tokenService.now());

		return authResponse(user, newRawToken);
	}

	@Transactional
	public void logout(String rawToken) {
		String tokenHash = tokenService.hashRefreshToken(rawToken);
		refreshTokenRepository.findByTokenHashForUpdate(tokenHash)
				// A refresh may have already rotated the token sent by logout.
				// Revoke its login family, not just the already-replaced row.
				.ifPresent(token -> refreshTokenRepository.revokeFamily(token.getFamilyId(), tokenService.now()));
	}

	@Transactional(readOnly = true)
	public UserResponse currentUser() {
		User user = userRepository.findById(currentUserProvider.requireUserId())
				.filter(User::isActive)
				.orElseThrow(() -> new BusinessException(
						"INVALID_TOKEN",
						"Access token is invalid",
						HttpStatus.UNAUTHORIZED));
		return UserResponse.from(user);
	}

	private AuthResponse createSession(User user, UUID familyId, ClientMetadata metadata) {
		String rawRefreshToken = tokenService.createRefreshToken();
		RefreshToken refreshToken = new RefreshToken(
				user,
				tokenService.hashRefreshToken(rawRefreshToken),
				familyId,
				tokenService.refreshTokenExpiry(),
				metadata.ipAddress(),
				metadata.userAgent());
		refreshTokenRepository.save(refreshToken);
		return authResponse(user, rawRefreshToken);
	}

	private AuthResponse authResponse(User user, String refreshToken) {
		return new AuthResponse(
				tokenService.createAccessToken(user),
				refreshToken,
				"Bearer",
				tokenService.accessTokenExpiresInSeconds(),
				UserResponse.from(user));
	}

	private void validateBcryptLength(String password) {
		if (password.getBytes(StandardCharsets.UTF_8).length > 72) {
			throw new BusinessException(
					"VALIDATION_ERROR",
					"Password must not exceed 72 UTF-8 bytes",
					HttpStatus.BAD_REQUEST);
		}
	}

	private BusinessException uniqueConstraintException(DataIntegrityViolationException exception) {
		String details = Optional.ofNullable(exception.getMostSpecificCause().getMessage())
				.orElse("")
				.toLowerCase();
		if (details.contains("uk_users_phone")) {
			return conflict("PHONE_ALREADY_EXISTS", "Phone is already registered");
		}
		if (details.contains("uk_users_email_lower")) {
			return conflict("EMAIL_ALREADY_EXISTS", "Email is already registered");
		}
		return conflict("ACCOUNT_ALREADY_EXISTS", "Account data is already registered");
	}

	private BusinessException invalidCredentials() {
		return new BusinessException(
				"INVALID_CREDENTIALS",
				"Email or password is invalid",
				HttpStatus.UNAUTHORIZED);
	}

	private BusinessException invalidGoogleCredential() {
		return new BusinessException(
				"GOOGLE_CREDENTIAL_INVALID",
				"Google credential is invalid",
				HttpStatus.UNAUTHORIZED);
	}

	private String normalizeGoogleName(String fullName, String email) {
		String candidate = fullName == null || fullName.isBlank()
				? email.substring(0, email.indexOf('@'))
				: normalizer.fullName(fullName);
		if (candidate.length() < 2) {
			candidate = "Google User";
		}
		return candidate.substring(0, Math.min(candidate.length(), 100));
	}

	private BusinessException conflict(String code, String message) {
		return new BusinessException(code, message, HttpStatus.CONFLICT);
	}
}
