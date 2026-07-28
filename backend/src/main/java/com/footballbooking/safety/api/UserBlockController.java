package com.footballbooking.safety.api;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.footballbooking.common.api.PageResponse;
import com.footballbooking.safety.application.UserBlockService;

@RestController
@RequestMapping("/api/users")
public class UserBlockController {

	private final UserBlockService userBlockService;

	public UserBlockController(UserBlockService userBlockService) {
		this.userBlockService = userBlockService;
	}

	@PutMapping("/{userId}/block")
	public BlockedUserResponse block(@PathVariable Long userId) {
		return userBlockService.block(userId);
	}

	@DeleteMapping("/{userId}/block")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void unblock(@PathVariable Long userId) {
		userBlockService.unblock(userId);
	}

	@GetMapping("/me/blocks")
	public PageResponse<BlockedUserResponse> listBlocked(
			@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "20") int size) {
		return userBlockService.listBlocked(page, size);
	}
}
