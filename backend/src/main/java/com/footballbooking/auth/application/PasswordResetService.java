package com.footballbooking.auth.application;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.footballbooking.auth.api.ForgotPasswordRequest;
import com.footballbooking.auth.api.ResetPasswordRequest;
import com.footballbooking.auth.domain.PasswordResetCode;
import com.footballbooking.auth.infrastructure.PasswordResetCodeRepository;
import com.footballbooking.auth.infrastructure.RefreshTokenRepository;
import com.footballbooking.config.security.AuthProperties;
import com.footballbooking.user.domain.User;
import com.footballbooking.user.infrastructure.UserRepository;

@Service
public class PasswordResetService {

	public static final String GENERIC_RESPONSE =
			"If an active account exists for this email, a reset code has been sent";

	private final UserRepository userRepository;
	private final PasswordResetCodeRepository codeRepository;
	private final RefreshTokenRepository refreshTokenRepository;
	private final PasswordResetMailSender mailSender;
	private final PasswordEncoder passwordEncoder;
	private final CredentialNormalizer normalizer;
	private final AuthProperties properties;
	private final Clock clock;
	private final SecureRandom secureRandom;
	private final String dummyCodeHash;

	public PasswordResetService(
			UserRepository userRepository,
			PasswordResetCodeRepository codeRepository,
			RefreshTokenRepository refreshTokenRepository,
			PasswordResetMailSender mailSender,
			PasswordEncoder passwordEncoder,
			CredentialNormalizer normalizer,
			AuthProperties properties,
			Clock clock,
			SecureRandom secureRandom) {
		this.userRepository = userRepository;
		this.codeRepository = codeRepository;
		this.refreshTokenRepository = refreshTokenRepository;
		this.mailSender = mailSender;
		this.passwordEncoder = passwordEncoder;
		this.normalizer = normalizer;
		this.properties = properties;
		this.clock = clock;
		this.secureRandom = secureRandom;
		this.dummyCodeHash = passwordEncoder.encode(UUID.randomUUID().toString());
	}

	@Transactional
	public String requestCode(ForgotPasswordRequest request) {
		String email = normalizer.email(request.email());
		Optional<User> candidate = userRepository.findByEmailForUpdate(email);
		if (candidate.isEmpty() || !candidate.get().isActive()) {
			return GENERIC_RESPONSE;
		}

		User user = candidate.get();
		Instant now = clock.instant();
		Optional<PasswordResetCode> previous =
				codeRepository.findFirstByUserEmailAndUsedAtIsNullOrderByCreatedAtDesc(email);
		if (previous.isPresent()
				&& previous.get().getCreatedAt().plus(properties.passwordResetResendInterval()).isAfter(now)) {
			return GENERIC_RESPONSE;
		}

		String code = String.format(Locale.ROOT, "%06d", secureRandom.nextInt(1_000_000));
		codeRepository.deleteAllForUser(user.getId());
		codeRepository.saveAndFlush(new PasswordResetCode(
				user,
				passwordEncoder.encode(code),
				now.plus(properties.passwordResetCodeTtl()),
				properties.passwordResetMaxAttempts()));
		mailSender.sendCode(user.getEmail(), user.getFullName(), code, properties.passwordResetCodeTtl());
		return GENERIC_RESPONSE;
	}

	@Transactional(noRollbackFor = InvalidPasswordResetCodeException.class)
	public void resetPassword(ResetPasswordRequest request) {
		validateBcryptLength(request.newPassword());
		String email = normalizer.email(request.email());
		// Match issuance's user -> reset-code order. Locking the code first can
		// deadlock with a resend that already holds the user row.
		userRepository.findByEmailForUpdate(email);
		PasswordResetCode resetCode = codeRepository
				.findFirstByUserEmailAndUsedAtIsNullOrderByCreatedAtDesc(email)
				.orElse(null);
		if (resetCode == null) {
			passwordEncoder.matches(request.code(), dummyCodeHash);
			throw new InvalidPasswordResetCodeException();
		}

		Instant now = clock.instant();
		if (!resetCode.canBeUsed(now)
				|| !resetCode.getUser().isActive()
				|| !passwordEncoder.matches(request.code(), resetCode.getCodeHash())) {
			if (resetCode.canBeUsed(now)) {
				resetCode.recordFailedAttempt();
				codeRepository.saveAndFlush(resetCode);
			}
			throw new InvalidPasswordResetCodeException();
		}

		User user = resetCode.getUser();
		user.changePassword(passwordEncoder.encode(request.newPassword()));
		resetCode.markUsed(now);
		userRepository.saveAndFlush(user);
		codeRepository.saveAndFlush(resetCode);
		refreshTokenRepository.revokeAllForUser(user.getId(), now);
	}

	private void validateBcryptLength(String password) {
		if (password.getBytes(StandardCharsets.UTF_8).length > 72) {
			throw new com.footballbooking.common.exception.BusinessException(
					"VALIDATION_ERROR",
					"New password must not exceed 72 UTF-8 bytes",
					org.springframework.http.HttpStatus.BAD_REQUEST);
		}
	}
}
