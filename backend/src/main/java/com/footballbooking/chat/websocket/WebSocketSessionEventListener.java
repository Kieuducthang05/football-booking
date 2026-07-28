package com.footballbooking.chat.websocket;

import java.security.Principal;

import org.springframework.context.event.EventListener;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.messaging.SessionConnectedEvent;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;

import com.footballbooking.chat.application.ChatPresenceService;
import com.footballbooking.chat.application.ChatMetrics;
import com.footballbooking.chat.application.ChatPresenceService.PresenceDisconnect;
import com.footballbooking.chat.infrastructure.ChatConversationMemberRepository;
import com.footballbooking.safety.application.UserBlockService;

@Component
public class WebSocketSessionEventListener {

	private final ChatPresenceService presenceService;
	private final ChatConversationMemberRepository memberRepository;
	private final UserBlockService userBlockService;
	private final ChatRealtimePublisher realtimePublisher;
	private final ChatMetrics chatMetrics;

	public WebSocketSessionEventListener(
			ChatPresenceService presenceService,
			ChatConversationMemberRepository memberRepository,
			UserBlockService userBlockService,
			ChatRealtimePublisher realtimePublisher,
			ChatMetrics chatMetrics) {
		this.presenceService = presenceService;
		this.memberRepository = memberRepository;
		this.userBlockService = userBlockService;
		this.realtimePublisher = realtimePublisher;
		this.chatMetrics = chatMetrics;
	}

	@EventListener
	public void connected(SessionConnectedEvent event) {
		StompHeaderAccessor accessor = StompHeaderAccessor.wrap(event.getMessage());
		Principal user = accessor.getUser();
		if (user == null || accessor.getSessionId() == null) {
			return;
		}
		Long userId = Long.valueOf(user.getName());
		chatMetrics.websocketConnected();
		if (presenceService.connect(accessor.getSessionId(), userId)) {
			publishPresence(userId, true);
		}
	}

	@EventListener
	public void disconnected(SessionDisconnectEvent event) {
		PresenceDisconnect change =
				presenceService.disconnect(event.getSessionId());
		chatMetrics.websocketDisconnected();
		if (change.becameOffline()) {
			publishPresence(change.userId(), false);
		}
	}

	private void publishPresence(Long userId, boolean online) {
		for (Long peerId : memberRepository.findConversationPeerIds(userId)) {
			if (!userBlockService.isBlockedEitherDirection(userId, peerId)) {
				realtimePublisher.send(
						peerId,
						"PRESENCE_CHANGED",
						null,
						new ChatPresencePayload(userId, online));
			}
		}
	}
}
