package com.footballbooking.notification.api;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.footballbooking.common.api.PageResponse;
import com.footballbooking.notification.application.NotificationService;

@RestController
@RequestMapping("/api/notifications")
public class NotificationController {

	private final NotificationService notificationService;

	public NotificationController(NotificationService notificationService) {
		this.notificationService = notificationService;
	}

	@GetMapping
	public PageResponse<NotificationResponse> list(
			@RequestParam(required = false) Boolean unread,
			@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "20") int size) {
		return notificationService.list(unread, page, size);
	}

	@GetMapping("/unread-count")
	public UnreadCountResponse unreadCount() {
		return notificationService.unreadCount();
	}

	@PatchMapping("/{id}/read")
	public NotificationResponse markRead(@PathVariable Long id) {
		return notificationService.markRead(id);
	}

	@PatchMapping("/read-all")
	public MarkAllReadResponse markAllRead() {
		return notificationService.markAllRead();
	}
}
