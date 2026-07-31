package com.footballbooking.owner.application;

import java.net.URI;
import java.net.URISyntaxException;
import java.time.Clock;
import java.util.ArrayList;
import java.util.HashSet;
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
import com.footballbooking.owner.api.CreateOwnerEvidenceRequest;
import com.footballbooking.owner.api.OwnerRequestResponse;
import com.footballbooking.owner.domain.OwnerRequest;
import com.footballbooking.owner.domain.EvidenceCategory;
import com.footballbooking.owner.domain.EvidenceSourceType;
import com.footballbooking.owner.domain.OwnerRequestEvidence;
import com.footballbooking.owner.domain.OwnerRequestStatus;
import com.footballbooking.owner.infrastructure.OwnerRequestRepository;
import com.footballbooking.owner.infrastructure.OwnerRequestEvidenceRepository;
import com.footballbooking.stadium.domain.Stadium;
import com.footballbooking.stadium.infrastructure.StadiumRepository;
import com.footballbooking.user.domain.User;
import com.footballbooking.user.domain.UserRole;
import com.footballbooking.user.infrastructure.UserRepository;

@Service
public class OwnerRequestService {

	private final OwnerRequestRepository ownerRequestRepository;
	private final OwnerRequestEvidenceRepository evidenceRepository;
	private final UserRepository userRepository;
	private final StadiumRepository stadiumRepository;
	private final CurrentUserProvider currentUserProvider;
	private final CredentialNormalizer normalizer;
	private final ApplicationEventPublisher eventPublisher;
	private final AdminAuditService auditService;
	private final Clock clock;

	public OwnerRequestService(
			OwnerRequestRepository ownerRequestRepository,
			OwnerRequestEvidenceRepository evidenceRepository,
			UserRepository userRepository,
			StadiumRepository stadiumRepository,
			CurrentUserProvider currentUserProvider,
			CredentialNormalizer normalizer,
			ApplicationEventPublisher eventPublisher,
			AdminAuditService auditService,
			Clock clock) {
		this.ownerRequestRepository = ownerRequestRepository;
		this.evidenceRepository = evidenceRepository;
		this.userRepository = userRepository;
		this.stadiumRepository = stadiumRepository;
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
		boolean extended = request.evidences() != null && !request.evidences().isEmpty();
		String representativeName = normalizeText(request.representativeName(), user.getFullName(), 2, 100);
		String contactEmail = request.contactEmail() == null || request.contactEmail().isBlank()
				? user.getEmail() : normalizer.email(request.contactEmail());
		String businessDescription = normalizeOptional(request.businessDescription(), 1000);
		String addressLine = normalizeRequiredIfExtended(request.addressLine(), "Address is required", 5, 255, extended);
		String ward = normalizeRequiredIfExtended(request.ward(), "Ward is required", 2, 100, extended);
		String district = normalizeRequiredIfExtended(request.district(), "District is invalid", 2, 100, false);
		String city = normalizeRequiredIfExtended(request.city(), "City is required", 2, 100, extended);
		String googleMapsUrl = request.googleMapsUrl() == null || request.googleMapsUrl().isBlank()
				? null : normalizeMapsUrl(request.googleMapsUrl());
		if (extended && googleMapsUrl == null) throw validationError("Google Maps URL is required");
		String locationNote = normalizeOptional(request.locationNote(), 500);

		List<CreateOwnerEvidenceRequest> evidenceRequests = new ArrayList<>();
		if (request.evidences() != null) evidenceRequests.addAll(request.evidences());
		for (String document : request.verificationDocuments() == null ? List.<String>of() : request.verificationDocuments()) {
			evidenceRequests.add(new CreateOwnerEvidenceRequest(
				EvidenceSourceType.LINK, EvidenceCategory.OTHER, null, null, document));
		}
		if (evidenceRequests.isEmpty() || evidenceRequests.size() > 10) {
			throw validationError("Between 1 and 10 evidences are required");
		}
		List<String> documents = legacyDocumentValues(evidenceRequests);
		OwnerRequest ownerRequest = OwnerRequest.create(user, businessName, contactPhone, documents,
				representativeName, contactEmail, addressLine, ward, district, city,
				googleMapsUrl, locationNote, businessDescription);
		try {
			OwnerRequest saved = ownerRequestRepository.saveAndFlush(ownerRequest);
			attachEvidences(saved, user, evidenceRequests);
			saved = ownerRequestRepository.saveAndFlush(saved);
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

	private void attachEvidences(OwnerRequest request, User user, List<CreateOwnerEvidenceRequest> evidenceRequests) {
		HashSet<String> unique = new HashSet<>();
		for (CreateOwnerEvidenceRequest item : evidenceRequests) {
			if (item == null || item.sourceType() == null || item.category() == null) {
				throw validationError("Evidence source type and category are required");
			}
			if (item.sourceType() == EvidenceSourceType.FILE) {
				if (item.fileId() == null) throw validationError("fileId is required for file evidence");
				OwnerRequestEvidence evidence = evidenceRepository
						.findTemporaryByIdAndOwnerForUpdate(item.fileId(), user.getId())
						.orElseThrow(() -> validationError("Evidence file is invalid or already attached"));
				if (!unique.add("file:" + evidence.getId())) throw validationError("Duplicate evidence is not allowed");
				evidence.attachTo(request, clock.instant());
				request.addEvidence(evidenceRepository.save(evidence));
			}
			else {
				String url = normalizeExternalUrl(item.externalUrl());
				if (!unique.add("url:" + url)) throw validationError("Duplicate evidence is not allowed");
				OwnerRequestEvidence evidence = OwnerRequestEvidence.link(
						user, item.category(), normalizeOptional(item.title(), 150), url);
					evidence.attachTo(request, clock.instant());
				request.addEvidence(evidenceRepository.save(evidence));
			}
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

	@Transactional(readOnly = true)
	public OwnerRequestResponse get(Long requestId) {
		return ownerRequestRepository.findById(requestId)
				.map(OwnerRequestResponse::from)
				.orElseThrow(() -> new ResourceNotFoundException("Owner request not found"));
	}

	@Transactional
	public OwnerRequestResponse approve(Long requestId) {
		User reviewer = requireCurrentUser();
		OwnerRequest ownerRequest = requirePendingRequestForUpdate(requestId);
		User applicant = ownerRequest.getUser();
		var reviewedAt = clock.instant();
		ownerRequest.approve(reviewer, reviewedAt);
		applicant.changeRole(UserRole.OWNER);
		userRepository.save(applicant);
		Stadium stadium = stadiumRepository.saveAndFlush(
				Stadium.fromApprovedOwnerRequest(ownerRequest, reviewer, reviewedAt));
		for (OwnerRequestEvidence evidence : ownerRequest.getEvidences()) {
			evidence.linkTo(stadium);
			stadium.addEvidence(evidenceRepository.save(evidence));
		}
		stadiumRepository.saveAndFlush(stadium);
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

	private List<String> legacyDocumentValues(List<CreateOwnerEvidenceRequest> evidences) {
		return evidences.stream().map(item -> item.sourceType() == EvidenceSourceType.LINK
				? item.externalUrl().trim() : "uploaded-file:" + item.fileId()).distinct().toList();
	}

	private String normalizeMapsUrl(String value) {
		try {
			URI uri = new URI(value.trim());
			String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase();
			if (!"https".equalsIgnoreCase(uri.getScheme())
					|| !(host.equals("maps.app.goo.gl") || host.equals("maps.google.com") || host.equals("www.google.com"))
					|| uri.getUserInfo() != null) throw validationError("Google Maps URL is invalid");
			return uri.toString();
		}
		catch (URISyntaxException exception) {
			throw validationError("Google Maps URL is invalid");
		}
	}

	private String normalizeExternalUrl(String value) {
		try {
			URI uri = new URI(value == null ? "" : value.trim());
			if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null || uri.getUserInfo() != null) {
				throw validationError("Evidence URL must be an absolute HTTPS URL");
			}
			return uri.toString();
		}
		catch (URISyntaxException exception) {
			throw validationError("Evidence URL must be an absolute HTTPS URL");
		}
	}

	private String normalizeRequiredIfExtended(String value, String message, int min, int max, boolean required) {
		if (value == null || value.isBlank()) {
			if (required) throw validationError(message);
			return null;
		}
		return normalizeText(value, null, min, max);
	}

	private String normalizeText(String value, String fallback, int min, int max) {
		String normalized = value == null || value.isBlank() ? fallback : value.trim().replaceAll("\\s+", " ");
		if (normalized == null || normalized.length() < min || normalized.length() > max) {
			throw validationError("Text field must contain between " + min + " and " + max + " characters");
		}
		return normalized;
	}

	private String normalizeOptional(String value, int max) {
		if (value == null || value.isBlank()) return null;
		String normalized = value.trim().replaceAll("\\s+", " ");
		if (normalized.length() > max) throw validationError("Text field is too long");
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
