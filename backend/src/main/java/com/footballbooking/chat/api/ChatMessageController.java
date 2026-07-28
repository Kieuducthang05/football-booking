package com.footballbooking.chat.api;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.footballbooking.chat.application.ChatHistoryService;
import com.footballbooking.chat.application.ChatMessageService;
import com.footballbooking.common.api.CursorPageResponse;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/chat")
public class ChatMessageController {

	private final ChatHistoryService historyService;
	private final ChatMessageService messageService;

	public ChatMessageController(
			ChatHistoryService historyService,
			ChatMessageService messageService) {
		this.historyService = historyService;
		this.messageService = messageService;
	}

	@GetMapping("/conversations/{conversationId}/messages")
	public CursorPageResponse<MessageResponse> history(
			@PathVariable Long conversationId,
			@RequestParam(required = false) String before,
			@RequestParam(defaultValue = "30") int size) {
		return historyService.history(conversationId, before, size);
	}

	@PostMapping("/conversations/{conversationId}/messages")
	@ResponseStatus(HttpStatus.CREATED)
	public MessageResponse send(
			@PathVariable Long conversationId,
			@Valid @RequestBody SendMessageRequest request) {
		return messageService.send(conversationId, request);
	}

	@PatchMapping("/messages/{messageId}")
	public MessageResponse update(
			@PathVariable Long messageId,
			@Valid @RequestBody UpdateMessageRequest request) {
		return messageService.update(messageId, request);
	}

	@DeleteMapping("/messages/{messageId}")
	public MessageResponse delete(@PathVariable Long messageId) {
		return messageService.delete(messageId);
	}
}
