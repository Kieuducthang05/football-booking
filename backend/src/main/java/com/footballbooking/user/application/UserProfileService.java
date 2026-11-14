package com.footballbooking.user.application;

import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.footballbooking.auth.application.CredentialNormalizer;
import com.footballbooking.auth.infrastructure.RefreshTokenRepository;
import com.footballbooking.common.exception.BusinessException;
import com.footballbooking.config.security.CurrentUserProvider;
import com.footballbooking.file.application.StoredFileDescriptor;
import com.footballbooking.file.application.StoredFileService;
import com.footballbooking.file.domain.StoredFilePurpose;
import com.footballbooking.user.api.ChangePasswordRequest;
import com.footballbooking.user.api.DeleteAccountRequest;
import com.footballbooking.user.api.ProfileResponse;
import com.footballbooking.user.api.UpdateProfileRequest;
import com.footballbooking.user.domain.User;
import com.footballbooking.user.infrastructure.UserRepository;

@Service
public class UserProfileService {
	private static final Pattern STORED_AVATAR_URL = Pattern.compile(
			"^/api/public/avatars/([1-9][0-9]*)$");

	private final UserRepository userRepository;
	private final RefreshTokenRepository refreshTokenRepository;
	private final CurrentUserProvider currentUserProvider;
	private final CredentialNormalizer normalizer;
	private final PasswordEncoder passwordEncoder;
	private final StoredFileService storedFileService;
	private final Clock clock;
	private final AccountReauthenticationService reauthentication;

	public UserProfileService(
			UserRepository userRepository,
			RefreshTokenRepository refreshTokenRepository,
			CurrentUserProvider currentUserProvider,
			CredentialNormalizer normalizer,
			PasswordEncoder passwordEncoder,
			StoredFileService storedFileService,
			Clock clock, AccountReauthenticationService reauthentication) {
		this.userRepository = userRepository;
		this.refreshTokenRepository = refreshTokenRepository;
		this.currentUserProvider = currentUserProvider;
		this.normalizer = normalizer;
		this.passwordEncoder = passwordEncoder;
		this.storedFileService = storedFileService;
		this.clock = clock;
		this.reauthentication = reauthentication;
	}

	@Transactional(readOnly = true)
	public ProfileResponse getProfile() {
		return ProfileResponse.from(requireCurrentUser());
	}

	@Transactional
	public ProfileResponse updateProfile(UpdateProfileRequest request) {
		User user = requireCurrentUser();
		String fullName = user.getFullName();
		String phone = user.getPhone();
		String avatarUrl = user.getAvatarUrl();
		Long previousAvatarFileId = storedAvatarFileId(avatarUrl);

		if (request.hasFullName()) {
			fullName = normalizeFullName(request.fullName());
		}
		if (request.hasPhone()) {
			phone = normalizer.phone(request.phone());
			if (phone != null && userRepository.existsByPhoneAndIdNot(phone, user.getId())) {
				throw phoneAlreadyExists();
			}
		}
		if (request.hasAvatarUrl()) {
			avatarUrl = normalizeAvatarUrl(request.avatarUrl());
		}
		if (request.hasAvatarFileId()) {
			if (request.avatarFileId() == null || request.avatarFileId() < 1) {
				throw validationError("Avatar file ID must be positive");
			}
			List<StoredFileDescriptor> attached = storedFileService.attachOwnedTemporaryFiles(
					user.getId(),
					StoredFilePurpose.AVATAR,
					List.of(request.avatarFileId()));
			avatarUrl = "/api/public/avatars/" + attached.getFirst().id();
		}

		user.updateProfile(fullName, phone, avatarUrl);
		ProfileResponse response;
		try {
			response = ProfileResponse.from(userRepository.saveAndFlush(user));
		}
		catch (DataIntegrityViolationException exception) {
			String details = Optional.ofNullable(exception.getMostSpecificCause().getMessage())
					.orElse("")
					.toLowerCase();
			if (details.contains("uk_users_phone")) {
				throw phoneAlreadyExists();
			}
			throw exception;
		}
		retireReplacedAvatar(user.getId(), previousAvatarFileId, storedAvatarFileId(avatarUrl));
		return response;
	}

	@Transactional
	public void changePassword(ChangePasswordRequest request) {
		User user = requireCurrentUser();
		reauthentication.checkAttempts(user);
		if (request.currentPassword().getBytes(StandardCharsets.UTF_8).length > 72) {
			throw validationError("Current password must not exceed 72 UTF-8 bytes");
		}
		if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
			throw new BusinessException(
					"CURRENT_PASSWORD_INVALID",
					"Current password is invalid",
					HttpStatus.BAD_REQUEST);
		}
		validateBcryptLength(request.newPassword());
		user.changePassword(passwordEncoder.encode(request.newPassword()));
		userRepository.saveAndFlush(user);
		refreshTokenRepository.revokeAllForUser(user.getId(), clock.instant());
	}

	@Transactional
	public void deleteAccount(DeleteAccountRequest request) {
		User user = requireCurrentUser();
		reauthentication.verify(user, request);
		Instant now = clock.instant();
		Long avatarFileId = storedAvatarFileId(user.getAvatarUrl());
		user.updateProfile(user.getFullName(), user.getPhone(), null);
		user.softDelete(now);
		refreshTokenRepository.revokeAllForUser(user.getId(), now);
		retireReplacedAvatar(user.getId(), avatarFileId, null);
	}

	private void retireReplacedAvatar(Long userId, Long previousFileId, Long currentFileId) {
		if (previousFileId != null && !previousFileId.equals(currentFileId)) {
			storedFileService.retireAttachedFile(
					previousFileId,
					userId,
					StoredFilePurpose.AVATAR);
		}
	}

	private Long storedAvatarFileId(String avatarUrl) {
		if (avatarUrl == null) {
			return null;
		}
		Matcher matcher = STORED_AVATAR_URL.matcher(avatarUrl);
		if (!matcher.matches()) {
			return null;
		}
		try {
			return Long.valueOf(matcher.group(1));
		}
		catch (NumberFormatException exception) {
			return null;
		}
	}

	private User requireCurrentUser() {
		return userRepository.findById(currentUserProvider.requireUserId())
				.filter(User::isActive)
				.orElseThrow(() -> new BusinessException(
						"INVALID_TOKEN",
						"Access token is invalid",
						HttpStatus.UNAUTHORIZED));
	}

	private String normalizeFullName(String fullName) {
		if (fullName == null) {
			throw validationError("Full name must not be null");
		}
		String normalized = normalizer.fullName(fullName);
		if (normalized.length() < 2 || normalized.length() > 100) {
			throw validationError("Full name must contain between 2 and 100 characters");
		}
		return normalized;
	}

	private String normalizeAvatarUrl(String avatarUrl) {
		if (avatarUrl == null || avatarUrl.isBlank()) {
			return null;
		}
		String normalized = avatarUrl.trim();
		try {
			URI uri = new URI(normalized);
			String scheme = uri.getScheme();
			if (uri.getHost() == null || uri.getUserInfo() != null || !"https".equalsIgnoreCase(scheme)) {
				throw validationError("Avatar URL must be an absolute HTTPS URL without user information");
			}
		}
		catch (URISyntaxException exception) {
			throw validationError("Avatar URL must be an absolute HTTPS URL without user information");
		}
		return normalized;
	}

	private void validateBcryptLength(String password) {
		if (password.getBytes(StandardCharsets.UTF_8).length > 72) {
			throw validationError("New password must not exceed 72 UTF-8 bytes");
		}
	}

	private BusinessException validationError(String message) {
		return new BusinessException("VALIDATION_ERROR", message, HttpStatus.BAD_REQUEST);
	}

	private BusinessException phoneAlreadyExists() {
		return new BusinessException(
				"PHONE_ALREADY_EXISTS",
				"Phone is already registered",
				HttpStatus.CONFLICT);
	}
}
