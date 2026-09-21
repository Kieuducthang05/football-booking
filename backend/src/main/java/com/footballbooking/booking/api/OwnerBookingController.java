package com.footballbooking.booking.api;

import java.time.LocalDate;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.footballbooking.booking.application.OwnerBookingManagementService;
import com.footballbooking.booking.application.OwnerOfflineBookingService;
import com.footballbooking.booking.domain.BookingStatus;
import com.footballbooking.common.api.PageResponse;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/owner/bookings")
public class OwnerBookingController {

	private final OwnerBookingManagementService bookingManagementService;
	private final OwnerOfflineBookingService offlineBookingService;

	public OwnerBookingController(
			OwnerBookingManagementService bookingManagementService,
			OwnerOfflineBookingService offlineBookingService) {
		this.bookingManagementService = bookingManagementService;
		this.offlineBookingService = offlineBookingService;
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	public BookingResponse createOffline(
			@Valid @RequestBody CreateOwnerOfflineBookingRequest request) {
		return offlineBookingService.create(request);
	}

	@GetMapping
	public PageResponse<BookingResponse> list(
			@RequestParam(required = false) Long stadiumId,
			@RequestParam(required = false) Long fieldId,
			@RequestParam(required = false)
			@DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
			@RequestParam(required = false) BookingStatus status,
			@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "20") int size) {
		return bookingManagementService.list(stadiumId, fieldId, date, status, page, size);
	}

	@GetMapping("/{id}")
	public BookingResponse get(@PathVariable Long id) {
		return bookingManagementService.get(id);
	}

	@PatchMapping("/{id}/confirm")
	public BookingResponse confirm(@PathVariable Long id) {
		return bookingManagementService.confirm(id);
	}

	@PatchMapping("/{id}/reject")
	public BookingResponse reject(
			@PathVariable Long id,
			@Valid @RequestBody RejectBookingRequest request) {
		return bookingManagementService.reject(id, request.reason());
	}

	@PatchMapping("/{id}/complete")
	public BookingResponse complete(@PathVariable Long id) {
		return bookingManagementService.complete(id);
	}
}
