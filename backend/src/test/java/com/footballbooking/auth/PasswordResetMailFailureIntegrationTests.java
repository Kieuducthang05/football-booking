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
