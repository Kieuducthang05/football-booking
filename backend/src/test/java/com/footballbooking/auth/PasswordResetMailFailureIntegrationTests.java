package com.footballbooking.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import com.footballbooking.PostgresIntegrationTest;
import com.footballbooking.auth.application.PasswordResetMailSender;
import com.footballbooking.auth.domain.PasswordResetCode;
import com.footballbooking.auth.infrastructure.PasswordResetCodeRepository;
import com.footballbooking.common.exception.BusinessException;
import com.footballbooking.user.domain.User;
import com.footballbooking.user.infrastructure.UserRepository;

@SpringBootTest(properties = "app.security.auth-rate-limit.enabled=false")
// This mock-specific context must release its connection pool before later suites.
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@AutoConfigureMockMvc
class PasswordResetMailFailureIntegrationTests extends PostgresIntegrationTest {
	@Autowired MockMvc mvc;
	@Autowired UserRepository users;
	@Autowired PasswordResetCodeRepository codes;
	@Autowired PasswordEncoder encoder;
	@Autowired JdbcTemplate jdbc;
	@MockitoBean PasswordResetMailSender sender;
	@Autowired com.footballbooking.auth.application.PasswordResetService resetService;
	@Autowired org.springframework.transaction.PlatformTransactionManager transactionManager;

	@Test
	@org.junit.jupiter.api.Timeout(45)
	void issuanceAndConsumptionCompleteAfterObservedDatabaseLockContention() throws Exception {
		String email = "reset-race-" + UUID.randomUUID() + "@example.test";
		User user = users.saveAndFlush(User.createCustomer(email, null, encoder.encode("StrongPass123"), "Test User"));
		codes.saveAndFlush(new PasswordResetCode(user, encoder.encode("123456"), Instant.now().plusSeconds(600), 5));
		var tx = new org.springframework.transaction.support.TransactionTemplate(transactionManager);
		String prefix = "reset-probe-" + UUID.randomUUID();
		var workers = java.util.concurrent.Executors.newFixedThreadPool(2);
		var futures = new java.util.ArrayList<java.util.concurrent.Future<?>>();
		try {
			tx.executeWithoutResult(ignored -> {
				jdbc.queryForList("select id from password_reset_codes where user_id = ? for update", user.getId());
				futures.add(workers.submit(() -> tx.executeWithoutResult(status -> {
					configureRaceTransaction(prefix + "-consume");
					resetService.resetPassword(new com.footballbooking.auth.api.ResetPasswordRequest(email, "123456", "ReplacementPass123"));
				})));
				awaitDatabaseWaiters(prefix, 1);
				futures.add(workers.submit(() -> tx.executeWithoutResult(status -> {
					configureRaceTransaction(prefix + "-issue");
					resetService.requestCode(new com.footballbooking.auth.api.ForgotPasswordRequest(email));
				})));
				// Observe both real PostgreSQL transactions waiting before releasing the code row.
				awaitDatabaseWaiters(prefix, 2);
			});
			for (var future : futures) future.get(15, java.util.concurrent.TimeUnit.SECONDS);
			User updated = users.findById(user.getId()).orElseThrow();
			assertThat(updated.getAuthVersion()).isEqualTo(user.getAuthVersion() + 1);
			assertThat(encoder.matches("ReplacementPass123", updated.getPasswordHash())).isTrue();
			assertThat(jdbc.queryForObject("select count(*) from password_reset_codes where user_id = ? and used_at is null and auth_version <> ?",
					Long.class, user.getId(), updated.getAuthVersion())).isZero();
		}
		finally {
			futures.forEach(future -> future.cancel(true));
			workers.shutdownNow();
			assertThat(workers.awaitTermination(12, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
			jdbc.update("delete from password_reset_codes where user_id = ?", user.getId());
			users.deleteById(user.getId());
		}
	}

	private void configureRaceTransaction(String name) {
		jdbc.queryForObject("select set_config('application_name', ?, true)", String.class, name);
		jdbc.execute("set local lock_timeout = '10s'");
		jdbc.execute("set local statement_timeout = '12s'");
	}

	private void awaitDatabaseWaiters(String prefix, int count) {
		long deadline = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(8);
		while (System.nanoTime() < deadline) {
			jdbc.execute("select pg_stat_clear_snapshot()");
			Long waiting = jdbc.queryForObject("select count(*) from pg_stat_activity where application_name like ? and wait_event_type = 'Lock'",
					Long.class, prefix + "%");
			if (waiting != null && waiting >= count) return;
			try { Thread.sleep(20); }
			catch (InterruptedException error) { Thread.currentThread().interrupt(); throw new IllegalStateException(error); }
		}
		throw new AssertionError("Expected PostgreSQL lock waiters were not observed");
	}

	@Test
	void failedDeliveryHidesAccountExistenceAndRollsBackReplacementOfPreviousCode() throws Exception {
		String email = "mail-privacy-" + UUID.randomUUID() + "@example.test";
		User user = users.saveAndFlush(User.createCustomer(email, null, encoder.encode("StrongPass123"), "Test User"));
		try {
			codes.saveAndFlush(new PasswordResetCode(
					user, encoder.encode("123456"), Instant.now().plusSeconds(600), 5));
			Long previousId = jdbc.queryForObject("select id from password_reset_codes where user_id = ?", Long.class, user.getId());
			jdbc.update("update password_reset_codes set created_at = CURRENT_TIMESTAMP - INTERVAL '1 hour' where id = ?", previousId);
			doThrow(new BusinessException("EMAIL_DELIVERY_UNAVAILABLE", "Private SMTP details", HttpStatus.SERVICE_UNAVAILABLE))
					.when(sender).sendCode(eq(email), anyString(), anyString(), any());
			String unknown = mvc.perform(post("/api/auth/forgot-password").contentType(MediaType.APPLICATION_JSON)
					.content("{\"email\":\"missing-" + UUID.randomUUID() + "@example.test\"}"))
					.andExpect(status().isAccepted()).andReturn().getResponse().getContentAsString();
			for (int attempt = 0; attempt < 2; attempt++) {
				String response = mvc.perform(post("/api/auth/forgot-password").contentType(MediaType.APPLICATION_JSON)
						.content("{\"email\":\"" + email + "\"}"))
						.andExpect(status().isAccepted()).andReturn().getResponse().getContentAsString();
				assertThat(response).isEqualTo(unknown);
				assertThat(jdbc.queryForList("select id from password_reset_codes where user_id = ?", Long.class, user.getId()))
						.isEqualTo(List.of(previousId));
			}
		}
		finally {
			jdbc.update("delete from password_reset_codes where user_id = ?", user.getId());
			users.deleteById(user.getId());
		}
	}
}
