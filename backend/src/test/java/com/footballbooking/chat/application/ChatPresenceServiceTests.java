package com.footballbooking.chat.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;

class ChatPresenceServiceTests {

	@Test
	void multipleTabsKeepUserOnlineUntilTheLastSessionDisconnects() {
		ChatPresenceService service = new ChatPresenceService(properties());

		assertThat(service.connect("first-tab", 7L)).isTrue();
		assertThat(service.connect("second-tab", 7L)).isFalse();
		assertThat(service.isOnline(7L)).isTrue();

		assertThat(service.disconnect("first-tab").becameOffline()).isFalse();
		assertThat(service.isOnline(7L)).isTrue();
		assertThat(service.disconnect("second-tab").becameOffline()).isTrue();
		assertThat(service.isOnline(7L)).isFalse();
	}

	@Test
	void activeConversationIsTrackedPerSession() {
		ChatPresenceService service = new ChatPresenceService(properties());
		service.connect("first-tab", 7L);
		service.connect("second-tab", 7L);

		service.setActiveConversation("first-tab", 7L, 10L);
		service.setActiveConversation("second-tab", 7L, 20L);

		assertThat(service.isViewing(7L, 10L)).isTrue();
		assertThat(service.isViewing(7L, 20L)).isTrue();
		service.setActiveConversation("first-tab", 7L, null);
		assertThat(service.isViewing(7L, 10L)).isFalse();
	}

	@Test
	void concurrentTabsEmitOnlyOneOnlineAndOneOfflineTransition() throws Exception {
		ChatPresenceService service = new ChatPresenceService(properties());
		CountDownLatch connectStart = new CountDownLatch(1);
		try (var executor = Executors.newFixedThreadPool(2)) {
			var connects = List.of(
					executor.submit(() -> {
						connectStart.await();
						return service.connect("first-tab", 7L);
					}),
					executor.submit(() -> {
						connectStart.await();
						return service.connect("second-tab", 7L);
					}));
			connectStart.countDown();
			long onlineTransitions = connects.stream()
					.filter(future -> {
						try {
							return future.get(5, TimeUnit.SECONDS);
						}
						catch (Exception exception) {
							throw new AssertionError(exception);
						}
					})
					.count();
			assertThat(onlineTransitions).isEqualTo(1);

			CountDownLatch disconnectStart = new CountDownLatch(1);
			var disconnects = List.of(
					executor.submit(() -> {
						disconnectStart.await();
						return service.disconnect("first-tab").becameOffline();
					}),
					executor.submit(() -> {
						disconnectStart.await();
						return service.disconnect("second-tab").becameOffline();
					}));
			disconnectStart.countDown();
			long offlineTransitions = disconnects.stream()
					.filter(future -> {
						try {
							return future.get(5, TimeUnit.SECONDS);
						}
						catch (Exception exception) {
							throw new AssertionError(exception);
						}
					})
					.count();
			assertThat(offlineTransitions).isEqualTo(1);
		}
	}

	private ChatProperties properties() {
		return new ChatProperties(
				4000,
				5,
				Duration.ofMinutes(15),
				Duration.ofSeconds(5),
				true,
				new ChatProperties.WebSocket(
						List.of("http://localhost:5173"),
						Duration.ofSeconds(10),
						Duration.ofSeconds(10),
						16_384,
						524_288,
						Duration.ofSeconds(10)));
	}
}
