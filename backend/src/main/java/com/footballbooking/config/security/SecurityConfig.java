package com.footballbooking.config.security;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Clock;
import java.util.List;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import com.footballbooking.storage.FileStorageProperties;
import com.footballbooking.auth.application.MailProperties;
import com.footballbooking.common.ratelimit.ActivityRateLimitProperties;

@Configuration
@EnableMethodSecurity
@EnableConfigurationProperties({
		AuthProperties.class,
		CorsProperties.class,
		LoginRateLimitProperties.class,
		ActivityRateLimitProperties.class,
		MailProperties.class,
		FileStorageProperties.class
})
public class SecurityConfig {

	@Bean
	SecurityFilterChain securityFilterChain(
			HttpSecurity http,
			DatabaseUserJwtAuthenticationConverter jwtAuthenticationConverter,
			RestAuthenticationEntryPoint authenticationEntryPoint,
			RestAccessDeniedHandler accessDeniedHandler) throws Exception {
		return http
				.csrf(AbstractHttpConfigurer::disable)
				.formLogin(AbstractHttpConfigurer::disable)
				.httpBasic(AbstractHttpConfigurer::disable)
				.sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
				.authorizeHttpRequests(authorize -> authorize
						.requestMatchers(HttpMethod.GET, "/api/stadiums", "/api/stadiums/")
						.authenticated()
						.requestMatchers(
								"/v3/api-docs/**",
								"/swagger-ui.html",
								"/swagger-ui/**",
								"/api/health",
								"/api/capabilities",
								"/api/public/avatars/**",
								"/api/public/stadiums/**",
								"/actuator/health",
								"/actuator/health/**",
								"/ws",
								"/ws/**",
								"/api/fields/*/availability",
								"/api/stadiums/**",
								"/api/payments/vnpay/ipn",
								"/api/payments/vnpay/return",
								"/api/auth/register",
								"/api/auth/login",
								"/api/auth/google",
								"/api/auth/forgot-password",
								"/api/auth/reset-password",
								"/api/auth/refresh-token",
								"/api/auth/logout")
						.permitAll()
						.requestMatchers("/actuator/prometheus").hasRole("ADMIN")
						.requestMatchers("/api/admin/**").hasRole("ADMIN")
						.requestMatchers(HttpMethod.GET, "/api/stadium-application-files/*/content")
						.hasAnyRole("CUSTOMER", "OWNER", "ADMIN")
						.requestMatchers("/api/stadium-applications/**", "/api/stadium-application-files/**")
						.hasAnyRole("CUSTOMER", "OWNER")
						.requestMatchers("/api/owner/stadiums/**").hasRole("OWNER")
						.requestMatchers("/api/owner/fields/**").hasRole("OWNER")
						.requestMatchers("/api/owner/bookings", "/api/owner/bookings/**").hasRole("OWNER")
						.requestMatchers("/api/demo/refunds/**", "/api/demo/jobs/refund/run", "/api/demo/jobs/expiry/run").hasRole("ADMIN")
						.requestMatchers("/api/owner/refunds/**").hasRole("OWNER")
						.requestMatchers("/api/owner/payments/**").hasRole("OWNER")
						.requestMatchers("/api/owner/**").hasAnyRole("OWNER", "OWNER_STAFF")
						.requestMatchers("/api/bookings/**").hasRole("CUSTOMER")
						.requestMatchers("/api/demo/payments/**", "/api/demo/bookings/*/checkout").hasRole("CUSTOMER")
						.requestMatchers("/api/payments", "/api/payments/**").hasRole("CUSTOMER")
						.requestMatchers("/api/reviews/**").hasRole("CUSTOMER")
						.anyRequest().authenticated())
				.oauth2ResourceServer(resourceServer -> resourceServer
						.jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter))
						.authenticationEntryPoint(authenticationEntryPoint))
				.exceptionHandling(exceptions -> exceptions
						.authenticationEntryPoint(authenticationEntryPoint)
						.accessDeniedHandler(accessDeniedHandler))
				.cors(Customizer.withDefaults())
				.build();
	}

	@Bean
	CorsConfigurationSource corsConfigurationSource(CorsProperties properties) {
		CorsConfiguration configuration = new CorsConfiguration();
		configuration.setAllowedOrigins(properties.allowedOrigins());
		configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
		configuration.setAllowedHeaders(List.of(
				"Authorization", "Content-Type", "X-Request-ID", "Idempotency-Key"));
		configuration.setExposedHeaders(List.of("X-Request-ID"));
		configuration.setAllowCredentials(false);
		configuration.setMaxAge(3600L);

		UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
		source.registerCorsConfiguration("/**", configuration);
		return source;
	}

	@Bean
	PasswordEncoder passwordEncoder() {
		return new BCryptPasswordEncoder();
	}

	@Bean
	Clock clock() {
		return Clock.systemUTC();
	}

	@Bean
	SecureRandom secureRandom() {
		return new SecureRandom();
	}

	@Bean
	SecretKey jwtSecretKey(AuthProperties properties) {
		if (properties.jwtSecret() == null
				|| properties.jwtSecret().getBytes(StandardCharsets.UTF_8).length < 32) {
			throw new IllegalStateException("JWT_SECRET must contain at least 32 UTF-8 bytes");
		}
		if (properties.issuer() == null || properties.issuer().isBlank()) {
			throw new IllegalStateException("JWT issuer must not be blank");
		}
		if (properties.accessTokenTtl() == null || properties.accessTokenTtl().isNegative()
				|| properties.accessTokenTtl().isZero()) {
			throw new IllegalStateException("Access token TTL must be positive");
		}
		if (properties.refreshTokenTtl() == null || properties.refreshTokenTtl().isNegative()
				|| properties.refreshTokenTtl().isZero()) {
			throw new IllegalStateException("Refresh token TTL must be positive");
		}
		if (properties.defaultCountryCode() == null || !properties.defaultCountryCode().matches("^\\+[1-9][0-9]{0,3}$")) {
			throw new IllegalStateException("Default country code must use E.164 prefix format");
		}
		if (properties.passwordResetCodeTtl() == null
				|| properties.passwordResetCodeTtl().isZero()
				|| properties.passwordResetCodeTtl().isNegative()) {
			throw new IllegalStateException("Password reset code TTL must be positive");
		}
		if (properties.passwordResetResendInterval() == null
				|| properties.passwordResetResendInterval().isNegative()) {
			throw new IllegalStateException("Password reset resend interval must not be negative");
		}
		if (properties.passwordResetMaxAttempts() < 1) {
			throw new IllegalStateException("Password reset max attempts must be positive");
		}
		return new SecretKeySpec(properties.jwtSecret().getBytes(StandardCharsets.UTF_8), "HmacSHA256");
	}

	@Bean
	JwtEncoder jwtEncoder(SecretKey secretKey) {
		return NimbusJwtEncoder.withSecretKey(secretKey).algorithm(MacAlgorithm.HS256).build();
	}

	@Bean
	JwtDecoder jwtDecoder(SecretKey secretKey, AuthProperties properties) {
		NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(secretKey)
				.macAlgorithm(MacAlgorithm.HS256)
				.build();
		OAuth2TokenValidator<Jwt> accessTokenValidator = jwt -> {
			if ("access".equals(jwt.getClaimAsString("type"))) {
				return OAuth2TokenValidatorResult.success();
			}
			return OAuth2TokenValidatorResult.failure(new OAuth2Error(
					"invalid_token",
					"JWT type must be access",
					null));
		};
		decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
				JwtValidators.createDefaultWithIssuer(properties.issuer()),
				accessTokenValidator));
		return decoder;
	}
}
