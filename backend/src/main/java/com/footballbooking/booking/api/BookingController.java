package com.footballbooking.booking.api;

import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import com.footballbooking.booking.application.BookingService;
import com.footballbooking.booking.application.DemoCancellationService;
import io.swagger.v3.oas.annotations.Operation;
import com.footballbooking.booking.application.OnlineBookingCreateResult;
import com.footballbooking.common.exception.BusinessException;
import com.footballbooking.common.exception.ErrorResponse;

import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/bookings")
public class BookingController {

	private static final String IDEMPOTENCY_KEY_HEADER = "Idempotency-Key";
	private static final Pattern UUID_PATTERN = Pattern.compile(
			"^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$");

	private final BookingService bookingService;

	private final java.util.Optional<DemoCancellationService> cancellations;

	public BookingController(BookingService bookingService, java.util.Optional<DemoCancellationService> cancellations) {
		this.bookingService = bookingService;
		this.cancellations = cancellations;
	}

	@PostMapping
	@ApiResponses({
			@ApiResponse(
					responseCode = "201",
					description = "Booking created",
					content = @Content(schema = @Schema(implementation = BookingResponse.class))),
			@ApiResponse(
					responseCode = "200",
					description = "Committed command replayed",
					content = @Content(schema = @Schema(implementation = BookingResponse.class))),
			@ApiResponse(
					responseCode = "400",
					description = "Missing or malformed idempotency key",
					content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
			@ApiResponse(
					responseCode = "409",
					description = "Booking conflict",
					content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
	})
	public ResponseEntity<BookingResponse> create(
			@Parameter(
					name = IDEMPOTENCY_KEY_HEADER,
					description = "Customer-scoped UUID command identity",
					required = true,
					schema = @Schema(type = "string", format = "uuid"))
			@RequestHeader(value = IDEMPOTENCY_KEY_HEADER, required = false) String rawCommandKey,
			@Valid @RequestBody CreateBookingRequest request) {
		UUID commandKey = requireCommandKey(rawCommandKey);
		OnlineBookingCreateResult result = bookingService.create(commandKey, request);
		return ResponseEntity
				.status(result.replayed() ? HttpStatus.OK : HttpStatus.CREATED)
				.body(result.booking());
	}

	@GetMapping("/me")
	public List<BookingResponse> listMine() {
		return bookingService.listMine();
	}

	@GetMapping("/{id}")
	public BookingResponse getMine(@PathVariable Long id) {
		return bookingService.getMine(id);
	}

	@PatchMapping("/{id}/cancel")
	@Operation(summary="Cancel my booking", description=DemoCancellationService.ERRORS)
	public BookingResponse cancel(@PathVariable Long id,
			@RequestHeader(value="Cancellation-Preview", required=false) String expected,
			@RequestBody(required=false) byte[] body) {
		if (body != null) throw new BusinessException("CANCEL_BODY_INVALID", "No body expected", HttpStatus.BAD_REQUEST);
		if (cancellations.isPresent()) return cancellations.get().cancel(id, null, expected);
		return bookingService.cancel(id);
	}

	private UUID requireCommandKey(String rawCommandKey) {
		if (rawCommandKey == null || rawCommandKey.isBlank()) {
			throw new BusinessException(
					"IDEMPOTENCY_KEY_REQUIRED",
					"Idempotency-Key is required for online booking creation",
					HttpStatus.BAD_REQUEST);
		}
		if (!UUID_PATTERN.matcher(rawCommandKey).matches()) {
			throw new BusinessException(
					"INVALID_IDEMPOTENCY_KEY",
					"Idempotency-Key must be a canonical UUID",
					HttpStatus.BAD_REQUEST);
		}
		return UUID.fromString(rawCommandKey);
	}
}
