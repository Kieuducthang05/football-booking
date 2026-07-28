package com.footballbooking.chat.application;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

import org.springframework.stereotype.Service;

import com.footballbooking.chat.domain.ChatConversationMember;
import com.footballbooking.chat.websocket.ChatRealtimePublisher;
import com.footballbooking.chat.websocket.ChatTypingPayload;

@Service
public class ChatTypingService {

	private static final long MINIMUM_INTERVAL_MILLIS = 1_000;

	private final ChatAccessService accessService;
	private final ChatProperties properties;
	private final ChatRealtimePublisher realtimePublisher;
	private final Clock clock;
	private final ConcurrentMap<TypingKey, Long> lastAcceptedAt = new ConcurrentHashMap<>();

	public ChatTypingService(
			ChatAccessService accessService,
			ChatProperties properties,
			ChatRealtimePublisher realtimePublisher,
			Clock clock) {
		this.accessService = accessService;
		this.properties = properties;
		this.realtimePublisher = realtimePublisher;
		this.clock = clock;
	}

	public void update(Long userId, Long conversationId, boolean typing) {
		accessService.requireActiveUser(userId);
		accessService.requireOwnedConversation(conversationId, userId);
		List<ChatConversationMember> members =
				accessService.requireDirectMembers(conversationId);
		Long otherUserId = accessService.otherUserId(members, userId);
		accessService.requireCanMessage(userId, otherUserId);
		long nowMillis = clock.millis();
		TypingKey key = new TypingKey(conversationId, userId);
		Long previous = lastAcceptedAt.putIfAbsent(key, nowMillis);
		if (previous != null) {
			if (nowMillis - previous < MINIMUM_INTERVAL_MILLIS) {
				return;
			}
			if (!lastAcceptedAt.replace(key, previous, nowMillis)) {
				return;
			}
		}
		Instant expiresAt = typing
				? clock.instant().plus(properties.typingExpiry())
				: clock.instant();
		realtimePublisher.send(
				otherUserId,
				typing ? "TYPING_STARTED" : "TYPING_STOPPED",
				conversationId,
				new ChatTypingPayload(
						conversationId,
						userId,
						typing,
						expiresAt));
		if (lastAcceptedAt.size() > 50_000) {
			long cutoff = nowMillis - properties.typingExpiry().multipliedBy(2).toMillis();
			lastAcceptedAt.entrySet().removeIf(entry -> entry.getValue() < cutoff);
		}
	}

	private record TypingKey(Long conversationId, Long userId) {
	}
}
