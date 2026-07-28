package com.footballbooking.chat.application;

import org.springframework.stereotype.Component;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;

@Component
public class ChatMetrics {

	private final MeterRegistry registry;
	private final Counter messageSendSuccess;
	private final Counter messageSendFailure;
	private final Counter websocketDeliverySuccess;
	private final Counter websocketDeliveryFailure;
	private final Counter websocketConnections;
	private final Counter websocketDisconnections;
	private final Timer messagePersistenceLatency;

	public ChatMetrics(
			MeterRegistry registry,
			ChatPresenceService presenceService) {
		this.registry = registry;
		this.messageSendSuccess = registry.counter(
				"football.chat.message.send.success");
		this.messageSendFailure = registry.counter(
				"football.chat.message.send.failure");
		this.websocketDeliverySuccess = registry.counter(
				"football.chat.websocket.delivery.success");
		this.websocketDeliveryFailure = registry.counter(
				"football.chat.websocket.delivery.failure");
		this.websocketConnections = registry.counter(
				"football.chat.websocket.connection");
		this.websocketDisconnections = registry.counter(
				"football.chat.websocket.disconnection");
		this.messagePersistenceLatency = Timer.builder(
				"football.chat.message.persistence")
				.description("Time spent validating and persisting a chat message")
				.register(registry);
		Gauge.builder(
				"football.chat.websocket.sessions.active",
				presenceService,
				ChatPresenceService::activeSessionCount)
				.register(registry);
		Gauge.builder(
				"football.chat.websocket.users.connected",
				presenceService,
				ChatPresenceService::connectedUserCount)
				.register(registry);
	}

	public Timer.Sample startMessagePersistence() {
		return Timer.start(registry);
	}

	public void messageSendSucceeded() {
		messageSendSuccess.increment();
	}

	public void messageSendFailed() {
		messageSendFailure.increment();
	}

	public void stopMessagePersistence(Timer.Sample sample) {
		sample.stop(messagePersistenceLatency);
	}

	public void websocketDeliverySucceeded() {
		websocketDeliverySuccess.increment();
	}

	public void websocketDeliveryFailed() {
		websocketDeliveryFailure.increment();
	}

	public void websocketConnected() {
		websocketConnections.increment();
	}

	public void websocketDisconnected() {
		websocketDisconnections.increment();
	}
}
