package com.footballbooking.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import com.footballbooking.auth.application.CredentialNormalizer;
import com.footballbooking.user.domain.User;
import com.footballbooking.user.domain.UserRole;
import com.footballbooking.user.infrastructure.UserRepository;

@Component
@ConditionalOnProperty(
		prefix = "app.admin",
		name = "bootstrap-enabled",
		havingValue = "true")
@EnableConfigurationProperties(AdminAccountProperties.class)
public class AdminAccountInitializer implements ApplicationRunner {

	private static final Logger LOGGER = LoggerFactory.getLogger(AdminAccountInitializer.class);
	private static final String ADMIN_FULL_NAME = "System Administrator";

	private final UserRepository userRepository;
	private final PasswordEncoder passwordEncoder;
	private final CredentialNormalizer credentialNormalizer;
	private final AdminAccountProperties properties;

	public AdminAccountInitializer(
			UserRepository userRepository,
			PasswordEncoder passwordEncoder,
			CredentialNormalizer credentialNormalizer,
			AdminAccountProperties properties) {
		this.userRepository = userRepository;
		this.passwordEncoder = passwordEncoder;
		this.credentialNormalizer = credentialNormalizer;
		this.properties = properties;
	}

	@Override
	public void run(ApplicationArguments arguments) {
		String email = credentialNormalizer.email(properties.email());
		if (userRepository.existsByEmail(email)) {
			LOGGER.info("Default admin account already exists, skipping initialization");
			return;
		}

		User admin = User.createCustomer(
				email,
				null,
				passwordEncoder.encode(properties.password()),
				ADMIN_FULL_NAME);
		admin.changeRole(UserRole.ADMIN);

		try {
			userRepository.saveAndFlush(admin);
			LOGGER.info("Default admin account created successfully");
		}
		catch (DataIntegrityViolationException exception) {
			if (userRepository.existsByEmail(email)) {
				LOGGER.info("Default admin account already exists, skipping initialization");
				return;
			}
			throw exception;
		}
	}
}
