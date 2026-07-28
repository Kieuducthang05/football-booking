package com.footballbooking.chat.application;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.footballbooking.chat.api.MessageResponse;
import com.footballbooking.chat.domain.ChatMessage;
import com.footballbooking.chat.infrastructure.ChatMessageRepository;
import com.footballbooking.common.api.CursorPageResponse;
import com.footballbooking.config.security.CurrentUserProvider;

@Service
public class ChatHistoryService {

	private final ChatMessageRepository messageRepository;
	private final ChatAccessService accessService;
	private final ChatResponseAssembler responseAssembler;
	private final ChatCursorSupport cursorSupport;
	private final CurrentUserProvider currentUserProvider;

	public ChatHistoryService(
			ChatMessageRepository messageRepository,
			ChatAccessService accessService,
			ChatResponseAssembler responseAssembler,
			ChatCursorSupport cursorSupport,
			CurrentUserProvider currentUserProvider) {
		this.messageRepository = messageRepository;
		this.accessService = accessService;
		this.responseAssembler = responseAssembler;
		this.cursorSupport = cursorSupport;
		this.currentUserProvider = currentUserProvider;
	}

	@Transactional(readOnly = true)
	public CursorPageResponse<MessageResponse> history(
			Long conversationId,
			String before,
			int size) {
		Long userId = currentUserProvider.requireUserId();
		accessService.requireActiveUser(userId);
		accessService.requireOwnedConversation(conversationId, userId);
		int requestedSize = cursorSupport.validateSize(size);
		ChatCursorSupport.CursorPosition position = cursorSupport.decode(before);
		List<ChatMessage> messages = messageRepository.findHistory(
				conversationId,
				position.createdAt() != null,
				position.createdAt(),
				position.id(),
				PageRequest.of(0, requestedSize + 1));
		return cursorSupport.descendingPage(
				messages,
				requestedSize,
				ChatMessage::getCreatedAt,
				ChatMessage::getId,
				selected -> {
					List<ChatMessage> chronological = new ArrayList<>(selected);
					Collections.reverse(chronological);
					return responseAssembler.messages(chronological, userId);
				});
	}
}
