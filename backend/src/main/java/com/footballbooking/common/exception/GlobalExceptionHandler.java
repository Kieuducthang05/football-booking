package com.footballbooking.common.exception;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

import jakarta.servlet.http.HttpServletRequest;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.web.firewall.RequestRejectedException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import com.footballbooking.common.logging.RequestIdFilter;
import com.footballbooking.common.ratelimit.ActivityRateLimitExceededException;
import com.footballbooking.occupancy.infrastructure.OccupancyConstraintViolationTranslator;

@RestControllerAdvice
public class GlobalExceptionHandler {

	private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

	@ExceptionHandler(ResourceNotFoundException.class)
	public ResponseEntity<ErrorResponse> handleNotFound(
			ResourceNotFoundException exception,
			HttpServletRequest request) {
		return buildResponse(
				HttpStatus.NOT_FOUND,
				"RESOURCE_NOT_FOUND",
				exception.getMessage(),
				request,
				Map.of());
	}

	@ExceptionHandler(BusinessException.class)
	public ResponseEntity<ErrorResponse> handleBusiness(
			BusinessException exception,
			HttpServletRequest request) {
		return buildResponse(
				exception.getStatus(),
				exception.getCode(),
				exception.getMessage(),
				request,
				Map.of());
	}

	@ExceptionHandler(MethodArgumentNotValidException.class)
	public ResponseEntity<ErrorResponse> handleValidation(
			MethodArgumentNotValidException exception,
			HttpServletRequest request) {
		Map<String, String> validationErrors = new LinkedHashMap<>();
		for (FieldError fieldError : exception.getBindingResult().getFieldErrors()) {
			validationErrors.putIfAbsent(fieldError.getField(), fieldError.getDefaultMessage());
		}

		return buildResponse(
				HttpStatus.BAD_REQUEST,
				"VALIDATION_ERROR",
				"Request validation failed",
				request,
				validationErrors);
	}

	@ExceptionHandler(HttpMessageNotReadableException.class)
	public ResponseEntity<ErrorResponse> handleUnreadableMessage(
			HttpMessageNotReadableException exception,
			HttpServletRequest request) {
		return buildResponse(
				HttpStatus.BAD_REQUEST,
				"MALFORMED_REQUEST",
				"Request body is missing or malformed",
				request,
				Map.of());
	}

	@ExceptionHandler(NoResourceFoundException.class)
	public ResponseEntity<ErrorResponse> handleNoResource(
			NoResourceFoundException exception,
			HttpServletRequest request) {
		return buildResponse(
				HttpStatus.NOT_FOUND,
				"RESOURCE_NOT_FOUND",
				"Resource not found",
				request,
				Map.of());
	}

	@ExceptionHandler(HttpRequestMethodNotSupportedException.class)
	public ResponseEntity<ErrorResponse> handleMethodNotSupported(
			HttpRequestMethodNotSupportedException exception,
			HttpServletRequest request) {
		return buildResponse(
				HttpStatus.METHOD_NOT_ALLOWED,
				"METHOD_NOT_ALLOWED",
				"HTTP method is not supported for this endpoint",
				request,
				Map.of());
	}

	@ExceptionHandler(HttpMediaTypeNotSupportedException.class)
	public ResponseEntity<ErrorResponse> handleMediaTypeNotSupported(
			HttpMediaTypeNotSupportedException exception,
			HttpServletRequest request) {
		return buildResponse(
				HttpStatus.UNSUPPORTED_MEDIA_TYPE,
				"UNSUPPORTED_MEDIA_TYPE",
				"Request media type is not supported",
				request,
				Map.of());
	}

	@ExceptionHandler(ActivityRateLimitExceededException.class)
	public ResponseEntity<ErrorResponse> handleActivityRateLimit(
			ActivityRateLimitExceededException exception,
			HttpServletRequest request) {
		return ResponseEntity.status(exception.getStatus())
				.header("Retry-After", Long.toString(exception.getRetryAfterSeconds()))
				.body(buildErrorResponse(
						exception.getStatus(),
						exception.getCode(),
						exception.getMessage(),
						request,
						Map.of()));
	}

	@ExceptionHandler(MaxUploadSizeExceededException.class)
	public ResponseEntity<ErrorResponse> handleMaxUploadSize(
			MaxUploadSizeExceededException exception,
			HttpServletRequest request) {
		boolean sharedFileUpload = request.getRequestURI().equals("/api/files")
				|| request.getRequestURI().equals("/api/files/");
		return buildResponse(
				HttpStatus.PAYLOAD_TOO_LARGE,
				sharedFileUpload ? "INVALID_STORED_FILE" : "INVALID_EVIDENCE_FILE",
				sharedFileUpload
						? "Uploaded file must not exceed 5 MB"
						: "Evidence file must not exceed 5 MB",
				request,
				Map.of());
	}

	@ExceptionHandler({
			MissingServletRequestParameterException.class,
			MissingServletRequestPartException.class,
			MethodArgumentTypeMismatchException.class,
			RequestRejectedException.class
	})
	public ResponseEntity<ErrorResponse> handleInvalidRequestParameter(
			Exception exception,
			HttpServletRequest request) {
		return buildResponse(
				HttpStatus.BAD_REQUEST,
				"INVALID_REQUEST_PARAMETER",
				"A request parameter is missing or invalid",
				request,
				Map.of());
	}

	@ExceptionHandler(Exception.class)
	public ResponseEntity<ErrorResponse> handleUnexpected(
			Exception exception,
			HttpServletRequest request) {
		log.error("Unexpected error type={} requestId={}", exception.getClass().getSimpleName(),
				request.getAttribute(RequestIdFilter.REQUEST_ATTRIBUTE));
		return buildResponse(
				HttpStatus.INTERNAL_SERVER_ERROR,
				"INTERNAL_ERROR",
				"An unexpected error occurred",
				request,
				Map.of());
	}

	private ResponseEntity<ErrorResponse> buildResponse(
			HttpStatus status,
			String code,
			String message,
			HttpServletRequest request,
			Map<String, String> validationErrors) {
		return ResponseEntity.status(status).body(buildErrorResponse(
				status, code, message, request, validationErrors));
	}

	@ExceptionHandler(DataIntegrityViolationException.class)
	public ResponseEntity<ErrorResponse> handleDataIntegrityViolation(
			DataIntegrityViolationException exception,
			HttpServletRequest request) {
		if (OccupancyConstraintViolationTranslator.isOccupancyConflict(exception)) {
			return buildResponse(
					HttpStatus.CONFLICT,
					"SLOT_OCCUPANCY_CONFLICT",
					"The requested field slot is no longer available",
					request,
					Map.of());
		}

		log.error("Unhandled data-integrity error type={} requestId={}", exception.getClass().getSimpleName(),
				request.getAttribute(RequestIdFilter.REQUEST_ATTRIBUTE));
		return buildResponse(
				HttpStatus.INTERNAL_SERVER_ERROR,
				"INTERNAL_ERROR",
				"An unexpected error occurred",
				request,
				Map.of());
	}

	private ErrorResponse buildErrorResponse(
			HttpStatus status,
			String code,
			String message,
			HttpServletRequest request,
			Map<String, String> validationErrors) {
		Object requestId = request.getAttribute(RequestIdFilter.REQUEST_ATTRIBUTE);
		return new ErrorResponse(
				Instant.now(),
				status.value(),
				status.getReasonPhrase(),
				code,
				message,
				request.getRequestURI(),
				requestId == null ? null : requestId.toString(),
				validationErrors);
	}
}
