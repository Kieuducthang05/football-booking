package com.footballbooking.chat.application;

import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

import org.springframework.stereotype.Service;

@Service
public class ChatPresenceService {

	private final ChatProperties properties;
	private final ConcurrentMap<String, SessionState> sessions = new ConcurrentHashMap<>();

	public ChatPresenceService(ChatProperties properties) {
		this.properties = properties;
	}

	public synchronized boolean connect(String sessionId, Long userId) {
		if (!properties.presenceEnabled()) {
			return false;
		}
		boolean wasOffline = !isOnline(userId);
		sessions.put(sessionId, new SessionState(userId, null));
		return wasOffline;
	}

	public synchronized PresenceDisconnect disconnect(String sessionId) {
		SessionState removed = sessions.remove(sessionId);
		return removed == null
				? new PresenceDisconnect(null, false)
				: new PresenceDisconnect(
						removed.userId(),
						!isOnline(removed.userId()));
	}

	public void setActiveConversation(
			String sessionId,
			Long userId,
			Long conversationId) {
		sessions.computeIfPresent(sessionId, (ignored, existing) ->
				existing.userId().equals(userId)
						? new SessionState(userId, conversationId)
						: existing);
	}

	public boolean isOnline(Long userId) {
		return properties.presenceEnabled()
				&& sessions.values().stream().anyMatch(
						session -> session.userId().equals(userId));
	}

	public boolean isViewing(Long userId, Long conversationId) {
		return properties.presenceEnabled()
				&& sessions.values().stream().anyMatch(
						session -> session.userId().equals(userId)
								&& Objects.equals(
										session.activeConversationId(),
										conversationId));
	}

	public int activeSessionCount() {
		return sessions.size();
	}

	public long connectedUserCount() {
		return sessions.values().stream().map(SessionState::userId).distinct().count();
	}

	private record SessionState(Long userId, Long activeConversationId) {
	}

	public record PresenceDisconnect(Long userId, boolean becameOffline) {
	}
}
