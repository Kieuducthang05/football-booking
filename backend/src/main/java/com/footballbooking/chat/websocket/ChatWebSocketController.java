package com.footballbooking.chat.websocket;

import java.security.Principal;

import org.springframework.messaging.handler.annotation.MessageExceptionHandler;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.annotation.SendToUser;
import org.springframework.stereotype.Controller;

import com.footballbooking.chat.application.ChatAccessService;
import com.footballbooking.chat.application.ChatPresenceService;
import com.footballbooking.chat.application.ChatTypingService;
import com.footballbooking.common.exception.BusinessException;

import jakarta.validation.Valid;

@Controller
public class ChatWebSocketController {

	private final ChatTypingService typingService;
	private final ChatPresenceService presenceService;
	private final ChatAccessService accessService;

	public ChatWebSocketController(
			ChatTypingService typingService,
			ChatPresenceService presenceService,
			ChatAccessService accessService) {
		this.typingService = typingService;
		this.presenceService = presenceService;
		this.accessService = accessService;
	}

	@MessageMapping("/chat.typing")
	public void typing(
			@Valid ChatTypingRequest request,
			Principal principal) {
		typingService.update(
				userId(principal),
				request.conversationId(),
				request.typing());
	}

	@MessageMapping("/chat.presence")
	public void presence(
			@Valid ChatPresenceRequest request,
			Principal principal,
			SimpMessageHeaderAccessor headers) {
		Long userId = userId(principal);
		if (request.activeConversationId() != null) {
			accessService.requireOwnedConversation(
					request.activeConversationId(),
					userId);
		}
		presenceService.setActiveConversation(
				headers.getSessionId(),
				userId,
				request.activeConversationId());
	}

	@MessageExceptionHandler(BusinessException.class)
	@SendToUser(destinations = "/queue/chat-errors", broadcast = false)
	public ChatSocketErrorResponse businessError(BusinessException exception) {
		return new ChatSocketErrorResponse(exception.getCode(), exception.getMessage());
	}

	@MessageExceptionHandler(Exception.class)
	@SendToUser(destinations = "/queue/chat-errors", broadcast = false)
	public ChatSocketErrorResponse unexpectedError(Exception exception) {
		return new ChatSocketErrorResponse(
				"CHAT_EVENT_REJECTED",
				"The chat event could not be processed");
	}

	private Long userId(Principal principal) {
		if (principal == null) {
			throw new IllegalArgumentException("WebSocket principal is required");
		}
		return Long.valueOf(principal.getName());
	}
}
