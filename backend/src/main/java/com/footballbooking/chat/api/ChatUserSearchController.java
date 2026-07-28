package com.footballbooking.chat.api;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.footballbooking.chat.application.ChatUserSearchService;
import com.footballbooking.common.api.PageResponse;

@RestController
@RequestMapping("/api/chat/users")
public class ChatUserSearchController {

	private final ChatUserSearchService searchService;

	public ChatUserSearchController(ChatUserSearchService searchService) {
		this.searchService = searchService;
	}

	@GetMapping
	public PageResponse<ChatUserSearchResponse> search(
			@RequestParam String query,
			@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "20") int size) {
		return searchService.search(query, page, size);
	}
}
