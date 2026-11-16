package com.footballbooking.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.ServerSocket;
import java.util.Properties;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.ExecutionException;

import org.junit.jupiter.api.Test;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSenderImpl;

class MailTimeoutTests {
	@Test
	void unresponsiveSmtpServerFailsWithinConfiguredReadTimeout() throws Exception {
		var environment = new StandardEnvironment();
		environment.getPropertySources().addLast(new YamlPropertySourceLoader()
				.load("mail", new ClassPathResource("application.yaml")).getFirst());
		var properties = new Properties();
		for (String key : new String[]{"connectiontimeout", "timeout", "writetimeout"}) {
			String value = environment.getRequiredProperty("spring.mail.properties.mail.smtp." + key);
			assertThat(Integer.parseInt(value)).isPositive();
			properties.setProperty("mail.smtp." + key, value);
		}
		try (var server = new ServerSocket(0, 1, java.net.InetAddress.getLoopbackAddress())) {
			server.setSoTimeout(10000);
			var sender = new JavaMailSenderImpl();
			sender.setHost(server.getInetAddress().getHostAddress());
			sender.setPort(server.getLocalPort());
			sender.setJavaMailProperties(properties);
			var message = new SimpleMailMessage();
			message.setFrom("sender@example.test");
			message.setTo("recipient@example.test");
			message.setText("timeout test");
			var executor = Executors.newSingleThreadExecutor();
			try {
				var delivery = executor.submit(() -> sender.send(message));
				// Accept TCP but deliberately send no SMTP greeting.
				try (var peer = server.accept()) {
					assertThatThrownBy(() -> delivery.get(15, TimeUnit.SECONDS))
							.isInstanceOf(ExecutionException.class)
							.hasCauseInstanceOf(MailException.class);
				}
			} finally {
				executor.shutdownNow();
			}
		}
	}
}
