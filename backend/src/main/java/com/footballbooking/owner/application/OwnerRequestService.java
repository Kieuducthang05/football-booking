package com.footballbooking.owner.application;

import java.net.URI;
import java.net.URISyntaxException;
import java.time.Clock;
import java.util.List;
import java.util.Optional;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.footballbooking.admin.application.AdminAuditService;
import com.footballbooking.auth.application.CredentialNormalizer;
import com.footballbooking.common.exception.BusinessException;
import com.footballbooking.common.exception.ResourceNotFoundException;
import com.footballbooking.config.security.CurrentUserProvider;
import com.footballbooking.owner.api.CreateOwnerRequestRequest;
import com.footballbooking.owner.api.OwnerRequestResponse;
import com.footballbooking.owner.domain.OwnerRequest;
import com.footballbooking.owner.domain.OwnerRequestStatus;
import com.footballbooking.owner.infrastructure.OwnerRequestRepository;
import com.footballbooking.user.domain.User;
import com.footballbooking.user.domain.UserRole;
import com.footballbooking.user.infrastructure.UserRepository;

@Service
public class OwnerRequestService {

	private final OwnerRequestRepository ownerRequestRepository;
	private final UserRepository userRepository;
	private final CurrentUserProvider currentUserProvider;
	private final CredentialNormalizer normalizer;
	private final ApplicationEventPublisher eventPublisher;
	private final AdminAuditService auditService;
	private final Clock clock;

	public OwnerRequestService(
			OwnerRequestRepository ownerRequestRepository,
			UserRepository userRepository,
			CurrentUserProvider currentUserProvider,
			CredentialNormalizer normalizer,
			ApplicationEventPublisher eventPublisher,
			AdminAuditService auditService,
			Clock clock) {
		this.ownerRequestRepository = ownerRequestRepository;
		this.userRepository = userRepository;
		this.currentUserProvider = currentUserProvider;
		this.normalizer = normalizer;
		this.eventPublisher = eventPublisher;
		this.auditService = auditService;
		this.clock = clock;
	}

	@Transactional
	public OwnerRequestResponse create(CreateOwnerRequestRequest request) {
		User user = requireCurrentUserForUpdate();
		if (user.getRole() != UserRole.CUSTOMER) {
			throw new BusinessException(
					"OWNER_REQUEST_NOT_ALLOWED",
					"Only customers can submit an owner request",
					HttpStatus.CONFLICT);
		}
		if (ownerRequestRepository.existsByUserIdAndStatus(user.getId(), OwnerRequestStatus.PENDING)) {
			throw pendingRequestExists();
		}

		String businessName = normalizeBusinessName(request.businessName());
		String contactPhone = normalizer.phone(request.contactPhone());
		List<String> documents = normalizeDocuments(request.verificationDocuments());
		OwnerRequest ownerRequest = OwnerRequest.create(user, businessName, contactPhone, documents);
		try {
			OwnerRequest saved = ownerRequestRepository.saveAndFlush(ownerRequest);
			eventPublisher.publishEvent(new OwnerRequestSubmittedEvent(
					saved.getId(),
					user.getId(),
					saved.getBusinessName()));
			return OwnerRequestResponse.from(saved);
		}
		catch (DataIntegrityViolationException exception) {
			String details = Optional.ofNullable(exception.getMostSpecificCause().getMessage())
					.orElse("")
					.toLowerCase();
			if (details.contains("uk_owner_requests_pending_user")) {
				throw pendingRequestExists();
			}
			throw exception;
		}
	}

	@Transactional(readOnly = true)
	public OwnerRequestResponse getMine() {
		Long userId = currentUserProvider.requireUserId();
		return ownerRequestRepository.findFirstByUserIdOrderByCreatedAtDesc(userId)
				.map(OwnerRequestResponse::from)
				.orElseThrow(() -> new ResourceNotFoundException("Owner request not found"));
	}

	@Transactional
	public OwnerRequestResponse cancelMine() {
		Long userId = currentUserProvider.requireUserId();
		OwnerRequest ownerRequest = ownerRequestRepository
				.findByUserIdAndStatusForUpdate(userId, OwnerRequestStatus.PENDING)
				.orElseThrow(() -> {
					if (ownerRequestRepository.findFirstByUserIdOrderByCreatedAtDesc(userId).isEmpty()) {
						return new ResourceNotFoundException("Owner request not found");
					}
					return requestNotPending();
				});
		ownerRequest.cancel();
		return OwnerRequestResponse.from(ownerRequestRepository.saveAndFlush(ownerRequest));
	}

	@Transactional(readOnly = true)
	public List<OwnerRequestResponse> list(OwnerRequestStatus status) {
		List<OwnerRequest> requests = status == null
				? ownerRequestRepository.findAllByOrderByCreatedAtDesc()
				: ownerRequestRepository.findAllByStatusOrderByCreatedAtDesc(status);
		return requests.stream().map(OwnerRequestResponse::from).toList();
	}

	@Transactional
	public OwnerRequestResponse approve(Long requestId) {
		User reviewer = requireCurrentUser();
		OwnerRequest ownerRequest = requirePendingRequestForUpdate(requestId);
		User applicant = ownerRequest.getUser();
		ownerRequest.approve(reviewer, clock.instant());
		applicant.changeRole(UserRole.OWNER);
		userRepository.save(applicant);
		OwnerRequestResponse response = OwnerRequestResponse.from(
				ownerRequestRepository.saveAndFlush(ownerRequest));
		auditService.record(
				reviewer.getId(),
				"OWNER_REQUEST_APPROVED",
				"OWNER_REQUEST",
				ownerRequest.getId(),
				OwnerRequestStatus.PENDING.name(),
				OwnerRequestStatus.APPROVED.name(),
				null);
		eventPublisher.publishEvent(new OwnerRequestDecisionEvent(
				ownerRequest.getId(),
				applicant.getId(),
				OwnerRequestStatus.APPROVED,
				null));
		return response;
	}

	@Transactional
	public OwnerRequestResponse reject(Long requestId, String rejectionReason) {
		User reviewer = requireCurrentUser();
		OwnerRequest ownerRequest = requirePendingRequestForUpdate(requestId);
		String reason = rejectionReason.trim().replaceAll("\\s+", " ");
		ownerRequest.reject(reviewer, clock.instant(), reason);
		OwnerRequestResponse response = OwnerRequestResponse.from(
				ownerRequestRepository.saveAndFlush(ownerRequest));
		auditService.record(
				reviewer.getId(),
				"OWNER_REQUEST_REJECTED",
				"OWNER_REQUEST",
				ownerRequest.getId(),
				OwnerRequestStatus.PENDING.name(),
				OwnerRequestStatus.REJECTED.name(),
				reason);
		eventPublisher.publishEvent(new OwnerRequestDecisionEvent(
				ownerRequest.getId(),
				ownerRequest.getUser().getId(),
				OwnerRequestStatus.REJECTED,
				reason));
		return response;
	}

	private OwnerRequest requirePendingRequestForUpdate(Long requestId) {
		OwnerRequest ownerRequest = ownerRequestRepository.findByIdForUpdate(requestId)
				.orElseThrow(() -> new ResourceNotFoundException("Owner request not found"));
		if (ownerRequest.getStatus() != OwnerRequestStatus.PENDING) {
			throw requestNotPending();
		}
		return ownerRequest;
	}

	private User requireCurrentUserForUpdate() {
		return userRepository.findByIdForUpdate(currentUserProvider.requireUserId())
				.filter(User::isActive)
				.orElseThrow(this::invalidToken);
	}

	private User requireCurrentUser() {
		return userRepository.findById(currentUserProvider.requireUserId())
				.filter(User::isActive)
				.orElseThrow(this::invalidToken);
	}

	private String normalizeBusinessName(String businessName) {
		String normalized = businessName.trim().replaceAll("\\s+", " ");
		if (normalized.length() < 2 || normalized.length() > 150) {
			throw validationError("Business name must contain between 2 and 150 characters");
		}
		return normalized;
	}

	private List<String> normalizeDocuments(List<String> documents) {
		List<String> normalized = documents.stream().map(String::trim).distinct().toList();
		if (normalized.size() != documents.size()) {
			throw validationError("Verification documents must not contain duplicates");
		}
		for (String document : normalized) {
			try {
				URI uri = new URI(document);
				if (uri.getHost() == null || !"https".equalsIgnoreCase(uri.getScheme())) {
					throw invalidDocumentUrl();
				}
			}
			catch (URISyntaxException exception) {
				throw invalidDocumentUrl();
			}
		}
		return normalized;
	}

	private BusinessException pendingRequestExists() {
		return new BusinessException(
				"OWNER_REQUEST_PENDING_EXISTS",
				"A pending owner request already exists",
				HttpStatus.CONFLICT);
	}

	private BusinessException requestNotPending() {
		return new BusinessException(
				"OWNER_REQUEST_NOT_PENDING",
				"Owner request is no longer pending",
				HttpStatus.CONFLICT);
	}

	private BusinessException invalidDocumentUrl() {
		return validationError("Verification document URLs must be absolute HTTPS URLs");
	}

	private BusinessException validationError(String message) {
		return new BusinessException("VALIDATION_ERROR", message, HttpStatus.BAD_REQUEST);
	}

	private BusinessException invalidToken() {
		return new BusinessException(
				"INVALID_TOKEN",
				"Access token is invalid",
				HttpStatus.UNAUTHORIZED);
	}
}
