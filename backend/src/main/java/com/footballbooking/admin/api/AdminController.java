package com.footballbooking.admin.api;

import java.time.LocalDate;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.footballbooking.admin.application.AdminService;
import com.footballbooking.booking.domain.BookingStatus;
import com.footballbooking.common.api.PageResponse;
import com.footballbooking.stadium.api.StadiumResponse;
import com.footballbooking.stadium.domain.StadiumStatus;
import com.footballbooking.user.domain.UserRole;
import com.footballbooking.user.domain.UserStatus;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/admin")
public class AdminController {

	private final AdminService adminService;

	public AdminController(AdminService adminService) {
		this.adminService = adminService;
	}

	@GetMapping("/users")
	public PageResponse<AdminUserResponse> listUsers(
			@RequestParam(required = false) String keyword,
			@RequestParam(required = false) UserRole role,
			@RequestParam(required = false) UserStatus status,
			@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "20") int size) {
		return adminService.listUsers(keyword, role, status, page, size);
	}

	@PatchMapping("/users/{id}/status")
	public AdminUserResponse changeUserStatus(
			@PathVariable Long id,
			@Valid @RequestBody ChangeUserStatusRequest request) {
		return adminService.changeUserStatus(id, request);
	}

	@GetMapping("/stadiums")
	public PageResponse<StadiumResponse> listStadiums(
			@RequestParam(required = false) String keyword,
			@RequestParam(required = false) String city,
			@RequestParam(required = false) Long ownerId,
			@RequestParam(required = false) StadiumStatus status,
			@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "20") int size) {
		return adminService.listStadiums(keyword, city, ownerId, status, page, size);
	}

	@PatchMapping("/stadiums/{id}/approve")
	public StadiumResponse approveStadium(@PathVariable Long id) {
		return adminService.approveStadium(id);
	}

	@PatchMapping("/stadiums/{id}/reject")
	public StadiumResponse rejectStadium(
			@PathVariable Long id,
			@Valid @RequestBody RejectStadiumRequest request) {
		return adminService.rejectStadium(id, request.reason());
	}

	@GetMapping("/bookings")
	public PageResponse<AdminBookingResponse> listBookings(
			@RequestParam(required = false) Long customerId,
			@RequestParam(required = false) Long stadiumId,
			@RequestParam(required = false) Long fieldId,
			@RequestParam(required = false)
			@DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
			@RequestParam(required = false) BookingStatus status,
			@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "20") int size) {
		return adminService.listBookings(customerId, stadiumId, fieldId, date, status, page, size);
	}
}
