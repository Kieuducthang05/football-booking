package com.footballbooking.admin.application;

import java.time.LocalDate;
import java.time.Clock;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.footballbooking.admin.api.AdminBookingResponse;
import com.footballbooking.admin.api.AdminUserResponse;
import com.footballbooking.admin.api.ChangeUserStatusRequest;
import com.footballbooking.booking.domain.Booking;
import com.footballbooking.booking.domain.BookingStatus;
import com.footballbooking.booking.infrastructure.BookingRepository;
import com.footballbooking.common.api.PageResponse;
import com.footballbooking.common.exception.BusinessException;
import com.footballbooking.common.exception.ResourceNotFoundException;
import com.footballbooking.config.security.CurrentUserProvider;
import com.footballbooking.stadium.api.StadiumResponse;
import com.footballbooking.stadium.domain.Stadium;
import com.footballbooking.stadium.domain.StadiumStatus;
import com.footballbooking.stadium.infrastructure.StadiumRepository;
import com.footballbooking.user.domain.User;
import com.footballbooking.user.domain.UserRole;
import com.footballbooking.user.domain.UserStatus;
import com.footballbooking.user.infrastructure.UserRepository;

import jakarta.persistence.criteria.JoinType;

@Service
public class AdminService {

	private static final int MAXIMUM_PAGE_SIZE = 100;

	private final UserRepository userRepository;
	private final StadiumRepository stadiumRepository;
	private final BookingRepository bookingRepository;
	private final CurrentUserProvider currentUserProvider;
	private final AdminAuditService auditService;
	private final ApplicationEventPublisher eventPublisher;
	private final Clock clock;

	public AdminService(
			UserRepository userRepository,
			StadiumRepository stadiumRepository,
			BookingRepository bookingRepository,
			CurrentUserProvider currentUserProvider,
			AdminAuditService auditService,
			ApplicationEventPublisher eventPublisher,
			Clock clock) {
		this.userRepository = userRepository;
		this.stadiumRepository = stadiumRepository;
		this.bookingRepository = bookingRepository;
		this.currentUserProvider = currentUserProvider;
		this.auditService = auditService;
		this.eventPublisher = eventPublisher;
		this.clock = clock;
	}

	@Transactional(readOnly = true)
	public PageResponse<AdminUserResponse> listUsers(
			String keyword,
			UserRole role,
			UserStatus status,
			int page,
			int size) {
		validatePage(page, size);
		String normalizedKeyword = normalizeFilter(keyword, 254, "keyword");
		Specification<User> specification = (root, query, builder) -> builder.and(
				normalizedKeyword == null
						? builder.conjunction()
						: builder.or(
								builder.like(builder.lower(root.get("email")), like(normalizedKeyword)),
								builder.like(builder.lower(root.get("fullName")), like(normalizedKeyword)),
								builder.like(builder.lower(root.get("phone")), like(normalizedKeyword))),
				role == null ? builder.conjunction() : builder.equal(root.get("role"), role),
				status == null ? builder.conjunction() : builder.equal(root.get("status"), status));
		Page<User> result = userRepository.findAll(specification, pageRequest(page, size));
		return PageResponse.of(
				result.getContent().stream().map(AdminUserResponse::from).toList(),
				page,
				size,
				result.getTotalElements());
	}

	@Transactional
	public AdminUserResponse changeUserStatus(Long userId, ChangeUserStatusRequest request) {
		Long adminId = currentUserProvider.requireUserId();
		if (request.status() == UserStatus.DELETED) {
			throw validationError("Admin status changes only support ACTIVE or BLOCKED");
		}
		if (adminId.equals(userId) && request.status() == UserStatus.BLOCKED) {
			throw new BusinessException(
					"ADMIN_SELF_BLOCK_NOT_ALLOWED",
					"Admin cannot block their own account",
					HttpStatus.CONFLICT);
		}
		User user = userRepository.findByIdForUpdate(userId)
				.orElseThrow(() -> new ResourceNotFoundException("User not found"));
		UserStatus oldStatus = user.getStatus();
		if (oldStatus == UserStatus.DELETED) {
			throw new BusinessException(
					"USER_STATUS_CHANGE_NOT_ALLOWED",
					"A deleted user cannot change status",
					HttpStatus.CONFLICT);
		}
		if (request.status() == UserStatus.BLOCKED) {
			user.block();
		}
		else {
			user.activate();
		}
		User saved = userRepository.saveAndFlush(user);
		auditService.record(
				adminId,
				"USER_STATUS_CHANGED",
				"USER",
				userId,
				oldStatus.name(),
				saved.getStatus().name(),
				normalizeReason(request.reason()));
		return AdminUserResponse.from(saved);
	}

	@Transactional(readOnly = true)
	public PageResponse<StadiumResponse> listStadiums(
			String keyword,
			String city,
			Long ownerId,
			StadiumStatus status,
			int page,
			int size) {
		validatePage(page, size);
		if (ownerId != null && ownerId < 1) {
			throw validationError("ownerId must be greater than zero");
		}
		String normalizedKeyword = normalizeFilter(keyword, 255, "keyword");
		String normalizedCity = normalizeFilter(city, 100, "city");
		Specification<Stadium> specification = (root, query, builder) -> builder.and(
				normalizedKeyword == null
						? builder.conjunction()
						: builder.or(
								builder.like(builder.lower(root.get("name")), like(normalizedKeyword)),
								builder.like(builder.lower(root.get("address")), like(normalizedKeyword))),
				normalizedCity == null
						? builder.conjunction()
						: builder.equal(builder.lower(root.get("city")), normalizedCity.toLowerCase()),
				ownerId == null
						? builder.conjunction()
						: builder.equal(root.get("owner").get("id"), ownerId),
				status == null ? builder.conjunction() : builder.equal(root.get("status"), status));
		Page<Stadium> result = stadiumRepository.findAll(specification, pageRequest(page, size));
		return PageResponse.of(
				result.getContent().stream().map(StadiumResponse::from).toList(),
				page,
				size,
				result.getTotalElements());
	}

	@Transactional
	public StadiumResponse approveStadium(Long stadiumId) {
		return moderateStadium(stadiumId, StadiumStatus.ACTIVE, null);
	}

	@Transactional
	public StadiumResponse rejectStadium(Long stadiumId, String reason) {
		return moderateStadium(stadiumId, StadiumStatus.REJECTED, normalizeRequiredReason(reason));
	}

	@Transactional(readOnly = true)
	public PageResponse<AdminBookingResponse> listBookings(
			Long customerId,
			Long stadiumId,
			Long fieldId,
			LocalDate date,
			BookingStatus status,
			int page,
			int size) {
		validatePage(page, size);
		validatePositive(customerId, "customerId");
		validatePositive(stadiumId, "stadiumId");
		validatePositive(fieldId, "fieldId");
		Specification<Booking> specification = (root, query, builder) -> {
			var field = root.join("field", JoinType.INNER);
			var stadium = field.join("stadium", JoinType.INNER);
			return builder.and(
					customerId == null
							? builder.conjunction()
							: builder.equal(root.get("customer").get("id"), customerId),
					stadiumId == null
							? builder.conjunction()
							: builder.equal(stadium.get("id"), stadiumId),
					fieldId == null
							? builder.conjunction()
							: builder.equal(field.get("id"), fieldId),
					date == null ? builder.conjunction() : builder.equal(root.get("bookingDate"), date),
					status == null ? builder.conjunction() : builder.equal(root.get("status"), status));
		};
		Page<Booking> result = bookingRepository.findAll(specification, pageRequest(page, size));
		return PageResponse.of(
				result.getContent().stream().map(AdminBookingResponse::from).toList(),
				page,
				size,
				result.getTotalElements());
	}

	private StadiumResponse moderateStadium(
			Long stadiumId,
			StadiumStatus targetStatus,
			String reason) {
		Long adminId = currentUserProvider.requireUserId();
		Stadium stadium = stadiumRepository.findByIdForUpdate(stadiumId)
				.orElseThrow(() -> new ResourceNotFoundException("Stadium not found"));
		if (stadium.getStatus() != StadiumStatus.PENDING_APPROVAL) {
			throw new BusinessException(
					"STADIUM_MODERATION_NOT_ALLOWED",
					"Only a pending stadium can be approved or rejected",
					HttpStatus.CONFLICT);
		}
		StadiumStatus oldStatus = stadium.getStatus();
		User reviewer = userRepository.findById(adminId)
				.orElseThrow(() -> new ResourceNotFoundException("Admin not found"));
		if (targetStatus == StadiumStatus.ACTIVE) {
			stadium.approve(reviewer, clock.instant());
		}
		else {
			stadium.reject(reviewer, clock.instant(), reason);
		}
		Stadium saved = stadiumRepository.saveAndFlush(stadium);
		auditService.record(
				adminId,
				targetStatus == StadiumStatus.ACTIVE ? "STADIUM_APPROVED" : "STADIUM_REJECTED",
				"STADIUM",
				stadiumId,
				oldStatus.name(),
				targetStatus.name(),
				reason);
		eventPublisher.publishEvent(new StadiumModeratedEvent(
				saved.getId(),
				saved.getOwner().getId(),
				saved.getName(),
				targetStatus,
				reason));
		return StadiumResponse.from(saved);
	}

	private PageRequest pageRequest(int page, int size) {
		return PageRequest.of(
				page,
				size,
				Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id")));
	}

	private void validatePage(int page, int size) {
		if (page < 0) {
			throw validationError("page must be greater than or equal to zero");
		}
		if (size < 1 || size > MAXIMUM_PAGE_SIZE) {
			throw validationError("size must be between 1 and 100");
		}
		if (page > Integer.MAX_VALUE / size) {
			throw validationError("page is too large");
		}
	}

	private void validatePositive(Long value, String name) {
		if (value != null && value < 1) {
			throw validationError(name + " must be greater than zero");
		}
	}

	private String normalizeFilter(String value, int maximumLength, String name) {
		if (value == null || value.isBlank()) {
			return null;
		}
		String normalized = value.trim().replaceAll("\\s+", " ");
		if (normalized.length() > maximumLength) {
			throw validationError(name + " is too long");
		}
		return normalized;
	}

	private String like(String value) {
		return "%" + value.toLowerCase() + "%";
	}

	private String normalizeReason(String reason) {
		if (reason == null || reason.isBlank()) {
			return null;
		}
		return reason.trim().replaceAll("\\s+", " ");
	}

	private String normalizeRequiredReason(String reason) {
		return reason.trim().replaceAll("\\s+", " ");
	}

	private BusinessException validationError(String message) {
		return new BusinessException("VALIDATION_ERROR", message, HttpStatus.BAD_REQUEST);
	}
}
