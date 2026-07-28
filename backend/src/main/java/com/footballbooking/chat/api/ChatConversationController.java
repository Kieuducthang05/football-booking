package com.footballbooking.chat.api;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.footballbooking.chat.application.ChatConversationService;
import com.footballbooking.chat.application.ChatReadService;
import com.footballbooking.common.api.CursorPageResponse;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/chat")
public class ChatConversationController {

	private final ChatConversationService conversationService;
	private final ChatReadService readService;

	public ChatConversationController(
			ChatConversationService conversationService,
			ChatReadService readService) {
		this.conversationService = conversationService;
		this.readService = readService;
	}

	@PostMapping("/conversations/direct")
	public ConversationResponse createDirect(
			@Valid @RequestBody CreateDirectConversationRequest request) {
		return conversationService.createDirect(request);
	}

	@GetMapping("/conversations")
	public CursorPageResponse<ConversationResponse> list(
			@RequestParam(required = false) String cursor,
			@RequestParam(defaultValue = "20") int size) {
		return conversationService.list(cursor, size);
	}

	@GetMapping("/conversations/{conversationId}")
	public ConversationResponse get(@PathVariable Long conversationId) {
		return conversationService.get(conversationId);
	}

	@PatchMapping("/conversations/{conversationId}/read")
	public ReadStateResponse markRead(
			@PathVariable Long conversationId,
			@Valid @RequestBody(required = false) MarkConversationReadRequest request) {
		return readService.markRead(conversationId, request);
	}

	@PatchMapping("/conversations/{conversationId}/mute")
	public ConversationResponse mute(
			@PathVariable Long conversationId,
			@RequestBody ConversationPreferenceRequest request) {
		return conversationService.setMuted(conversationId, request.enabled());
	}

	@PatchMapping("/conversations/{conversationId}/archive")
	public ConversationResponse archive(
			@PathVariable Long conversationId,
			@RequestBody ConversationPreferenceRequest request) {
		return conversationService.setArchived(conversationId, request.enabled());
	}

	@GetMapping("/unread-count")
	public ChatUnreadCountResponse unreadCount() {
		return conversationService.unreadCount();
	}
}
