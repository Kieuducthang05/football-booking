package com.footballbooking.booking;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistrar;
import org.springframework.test.context.TestContextManager;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** Standalone check with its own JVM, inherited PostgreSQL Testcontainer and a real loopback server. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = "server.address=127.0.0.1")
@Import(ScheduledHttpSmoke.TimerConfig.class)
public class ScheduledHttpSmoke extends BookingAutoCompletionIntegrationTests {
    @Autowired ConfigurableApplicationContext context;
    @Autowired PasswordEncoder encoder;
    @Autowired ObjectMapper json;
    private final HttpClient client = HttpClient.newHttpClient();

    @TestConfiguration
    static class TimerConfig {
        @Bean DynamicPropertyRegistrar automaticTicks() {
            return registry -> registry.add("app.booking.completion.delay-ms", () -> "250");
        }
    }

    public static void main(String[] args) throws Exception {
        var smoke = new ScheduledHttpSmoke();
        var manager = new TestContextManager(ScheduledHttpSmoke.class);
        manager.prepareTestInstance(smoke);
        try (var context = smoke.context) {
            smoke.check();
        }
    }

    void check() throws Exception {
        assertThat(jdbc.queryForObject("SELECT current_database()", String.class)).isEqualTo("football_booking_test");
        assertThat(context.getEnvironment().getProperty("app.booking.completion.delay-ms")).isEqualTo("250");
        var booking = fixture(false);
        String password = UUID.randomUUID().toString();
        String email = users.findById(booking.ownerId()).orElseThrow().getEmail();
        jdbc.update("UPDATE users SET password_hash = ? WHERE id = ?", encoder.encode(password), booking.ownerId());
        String path = "/api/owner/bookings/" + booking.id();
        clock.at = END.minusSeconds(1);
        String token = send(request("/api/auth/login").header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(Map.of("email", email, "password", password)))),
                200).get("accessToken").asText();
        String auth = "Bearer " + token;
        assertThat(send(request(path).header("Authorization", auth), 200).get("status").asText()).isEqualTo("CONFIRMED");
        send(request(path + "/complete").header("Authorization", auth).method("PATCH", HttpRequest.BodyPublishers.noBody()), 409);
        assertPending(booking);
        clock.at = END;
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(15);
        while (System.nanoTime() < deadline && jdbc.queryForObject(
                "SELECT count(*) FROM booking_completion_attempts WHERE booking_id = ? AND outcome = 'COMPLETED'",
                Integer.class, booking.id()) == 0) {
            Thread.sleep(100);
        }
        assertThat(jdbc.queryForObject("SELECT outcome FROM booking_completion_attempts WHERE booking_id = ?",
                String.class, booking.id())).isEqualTo("COMPLETED");
        assertCompleted(booking, END, 1);
        assertThat(jdbc.queryForObject("SELECT transition_source FROM booking_status_history WHERE booking_id = ?",
                String.class, booking.id())).isEqualTo("SYSTEM_COMPLETION");
        assertThat(send(request(path).header("Authorization", auth), 200).get("status").asText()).isEqualTo("COMPLETED");
        var replay = send(request(path + "/complete").header("Authorization", auth)
                .method("PATCH", HttpRequest.BodyPublishers.noBody()), 200);
        assertThat(replay.get("status").asText()).isEqualTo("COMPLETED");
        assertCompleted(booking, END, 1);
        System.out.println("S207_HTTP PASS login=200 before=CONFIRMED early=409 timer=SYSTEM_COMPLETION after=COMPLETED replay=200 history=1 notification=1");
    }

    HttpRequest.Builder request(String path) {
        String port = context.getEnvironment().getRequiredProperty("local.server.port");
        return HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path)).timeout(Duration.ofSeconds(10));
    }

    JsonNode send(HttpRequest.Builder request, int expected) throws Exception {
        var response = client.send(request.build(), HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).isEqualTo(expected);
        return json.readTree(response.body());
    }
}
