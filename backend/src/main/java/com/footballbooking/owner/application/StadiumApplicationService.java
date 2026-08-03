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
import com.footballbooking.owner.api.CreateStadiumApplicationRequest;
import com.footballbooking.owner.api.CreateStadiumApplicationEvidenceRequest;
import com.footballbooking.owner.api.StadiumApplicationResponse;
import com.footballbooking.owner.domain.StadiumApplication;
import com.footballbooking.owner.domain.EvidenceCategory;
import com.footballbooking.owner.domain.EvidenceSourceType;
import com.footballbooking.owner.domain.StadiumApplicationEvidence;
import com.footballbooking.owner.domain.StadiumApplicationStatus;
import com.footballbooking.owner.infrastructure.StadiumApplicationRepository;
import com.footballbooking.owner.infrastructure.StadiumApplicationEvidenceRepository;
import com.footballbooking.stadium.domain.Stadium;
import com.footballbooking.stadium.infrastructure.StadiumRepository;
import com.footballbooking.user.domain.User;
import com.footballbooking.user.domain.UserRole;
import com.footballbooking.user.infrastructure.UserRepository;

@Service
public class StadiumApplicationService {

	private final StadiumApplicationRepository applicationRepository;
	private final StadiumApplicationEvidenceRepository evidenceRepository;
	private final UserRepository userRepository;
	private final StadiumRepository stadiumRepository;
	private final CurrentUserProvider currentUserProvider;
	private final CredentialNormalizer normalizer;
	private final ApplicationEventPublisher eventPublisher;
	private final AdminAuditService auditService;
	private final Clock clock;

	public StadiumApplicationService(
			StadiumApplicationRepository applicationRepository,
			StadiumApplicationEvidenceRepository evidenceRepository,
			UserRepository userRepository,
			StadiumRepository stadiumRepository,
			CurrentUserProvider currentUserProvider,
			CredentialNormalizer normalizer,
			ApplicationEventPublisher eventPublisher,
			AdminAuditService auditService,
			Clock clock) {
		this.applicationRepository = applicationRepository;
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
	public StadiumApplicationResponse create(CreateStadiumApplicationRequest request) {
		User user = requireCurrentUserForUpdate();
		if (user.getRole() != UserRole.CUSTOMER && user.getRole() != UserRole.OWNER) {
			throw new BusinessException(
					"STADIUM_APPLICATION_NOT_ALLOWED",
					"Only customers and owners can submit a stadium application",
					HttpStatus.CONFLICT);
		}
		if (applicationRepository.existsByUserIdAndStatus(user.getId(), StadiumApplicationStatus.PENDING)) {
			throw pendingApplicationExists();
		}

		String businessName = normalizeBusinessName(request.businessName());
		String contactPhone = normalizer.phone(request.contactPhone());
		String representativeName = normalizeText(request.representativeName(), user.getFullName(), 2, 100);
		String contactEmail = request.contactEmail() == null || request.contactEmail().isBlank()
				? user.getEmail() : normalizer.email(request.contactEmail());
		String businessDescription = normalizeOptional(request.businessDescription(), 1000);
		String addressLine = normalizeRequired(request.addressLine(), "Address is required", 5, 255);
		String ward = normalizeRequired(request.ward(), "Ward is required", 2, 100);
		String district = normalizeRequiredIfExtended(request.district(), "District is invalid", 2, 100, false);
		String city = normalizeRequired(request.city(), "City is required", 2, 100);
		String googleMapsUrl = request.googleMapsUrl() == null || request.googleMapsUrl().isBlank()
				? null : normalizeMapsUrl(request.googleMapsUrl());
		if (googleMapsUrl == null) throw validationError("Google Maps URL is required");
		String locationNote = normalizeOptional(request.locationNote(), 500);

		List<CreateStadiumApplicationEvidenceRequest> evidenceRequests = new ArrayList<>();
		if (request.evidences() != null) evidenceRequests.addAll(request.evidences());
		for (String document : request.verificationDocuments() == null ? List.<String>of() : request.verificationDocuments()) {
			evidenceRequests.add(new CreateStadiumApplicationEvidenceRequest(
				EvidenceSourceType.LINK, EvidenceCategory.OTHER, null, null, document));
		}
		if (evidenceRequests.isEmpty() || evidenceRequests.size() > 10) {
			throw validationError("Between 1 and 10 evidences are required");
		}
		List<String> documents = legacyDocumentValues(evidenceRequests);
		StadiumApplication application = StadiumApplication.create(user, businessName, contactPhone, documents,
				representativeName, contactEmail, addressLine, ward, district, city,
				googleMapsUrl, locationNote, businessDescription);
		try {
			StadiumApplication saved = applicationRepository.saveAndFlush(application);
			attachEvidences(saved, user, evidenceRequests);
			saved = applicationRepository.saveAndFlush(saved);
			eventPublisher.publishEvent(new StadiumApplicationSubmittedEvent(
					saved.getId(),
					user.getId(),
					saved.getBusinessName()));
			return StadiumApplicationResponse.from(saved);
		}
		catch (DataIntegrityViolationException exception) {
			String details = Optional.ofNullable(exception.getMostSpecificCause().getMessage())
					.orElse("")
					.toLowerCase();
			if (details.contains("uk_stadium_applications_pending_user")) {
				throw pendingApplicationExists();
			}
			throw exception;
		}
	}

	private void attachEvidences(StadiumApplication application, User user,
			List<CreateStadiumApplicationEvidenceRequest> evidenceRequests) {
		HashSet<String> unique = new HashSet<>();
		for (CreateStadiumApplicationEvidenceRequest item : evidenceRequests) {
			if (item == null || item.sourceType() == null || item.category() == null) {
				throw validationError("Evidence source type and category are required");
			}
			if (item.sourceType() == EvidenceSourceType.FILE) {
				if (item.fileId() == null) throw validationError("fileId is required for file evidence");
				StadiumApplicationEvidence evidence = evidenceRepository
						.findTemporaryByIdAndOwnerForUpdate(item.fileId(), user.getId())
						.orElseThrow(() -> validationError("Evidence file is invalid or already attached"));
				if (!unique.add("file:" + evidence.getId())) throw validationError("Duplicate evidence is not allowed");
				evidence.attachTo(application, clock.instant());
				application.addEvidence(evidenceRepository.save(evidence));
			}
			else {
				String url = normalizeExternalUrl(item.externalUrl());
				if (!unique.add("url:" + url)) throw validationError("Duplicate evidence is not allowed");
				StadiumApplicationEvidence evidence = StadiumApplicationEvidence.link(
						user, item.category(), normalizeOptional(item.title(), 150), url);
				evidence.attachTo(application, clock.instant());
				application.addEvidence(evidenceRepository.save(evidence));
			}
		}
	}

	@Transactional(readOnly = true)
	public StadiumApplicationResponse getMine() {
		Long userId = currentUserProvider.requireUserId();
		return applicationRepository.findFirstByUserIdOrderByCreatedAtDesc(userId)
				.map(StadiumApplicationResponse::from)
				.orElseThrow(() -> new ResourceNotFoundException("Stadium application not found"));
	}

	@Transactional
	public StadiumApplicationResponse cancelMine() {
		Long userId = currentUserProvider.requireUserId();
		StadiumApplication application = applicationRepository
				.findByUserIdAndStatusForUpdate(userId, StadiumApplicationStatus.PENDING)
				.orElseThrow(() -> {
					if (applicationRepository.findFirstByUserIdOrderByCreatedAtDesc(userId).isEmpty()) {
						return new ResourceNotFoundException("Stadium application not found");
					}
					return applicationNotPending();
				});
		application.cancel();
		return StadiumApplicationResponse.from(applicationRepository.saveAndFlush(application));
	}

	@Transactional(readOnly = true)
	public List<StadiumApplicationResponse> list(StadiumApplicationStatus status) {
		List<StadiumApplication> applications = status == null
				? applicationRepository.findAllByOrderByCreatedAtDesc()
				: applicationRepository.findAllByStatusOrderByCreatedAtDesc(status);
		return applications.stream().map(StadiumApplicationResponse::from).toList();
	}

	@Transactional(readOnly = true)
	public StadiumApplicationResponse get(Long applicationId) {
		return applicationRepository.findById(applicationId)
				.map(StadiumApplicationResponse::from)
				.orElseThrow(() -> new ResourceNotFoundException("Stadium application not found"));
	}

	@Transactional
	public StadiumApplicationResponse approve(Long applicationId) {
		User reviewer = requireCurrentUser();
		StadiumApplication application = requirePendingApplicationForUpdate(applicationId);
		User applicant = userRepository.findByIdForUpdate(application.getUser().getId())
				.filter(User::isActive)
				.orElseThrow(() -> new BusinessException(
						"STADIUM_APPLICATION_APPLICANT_INVALID",
						"The stadium applicant is no longer active",
						HttpStatus.CONFLICT));
		if (applicant.getRole() != UserRole.CUSTOMER && applicant.getRole() != UserRole.OWNER) {
			throw new BusinessException(
					"STADIUM_APPLICATION_APPLICANT_ROLE_INVALID",
					"The applicant role is not eligible for stadium approval",
					HttpStatus.CONFLICT);
		}
		var reviewedAt = clock.instant();
		application.approve(reviewer, reviewedAt);
		if (applicant.getRole() == UserRole.CUSTOMER) {
			applicant.changeRole(UserRole.OWNER);
			userRepository.save(applicant);
		}
		Stadium stadium = stadiumRepository.saveAndFlush(
				Stadium.fromApprovedApplication(application, reviewer, reviewedAt));
		for (StadiumApplicationEvidence evidence : application.getEvidences()) {
			evidence.linkTo(stadium);
			stadium.addEvidence(evidenceRepository.save(evidence));
		}
		stadiumRepository.saveAndFlush(stadium);
		StadiumApplicationResponse response = StadiumApplicationResponse.from(
				applicationRepository.saveAndFlush(application));
		auditService.record(
				reviewer.getId(),
				"STADIUM_APPLICATION_APPROVED",
				"STADIUM_APPLICATION",
				application.getId(),
				StadiumApplicationStatus.PENDING.name(),
				StadiumApplicationStatus.APPROVED.name(),
				null);
		eventPublisher.publishEvent(new StadiumApplicationDecisionEvent(
				application.getId(),
				applicant.getId(),
				StadiumApplicationStatus.APPROVED,
				null));
		return response;
	}

	@Transactional
	public StadiumApplicationResponse reject(Long applicationId, String rejectionReason) {
		User reviewer = requireCurrentUser();
		StadiumApplication application = requirePendingApplicationForUpdate(applicationId);
		String reason = rejectionReason.trim().replaceAll("\\s+", " ");
		application.reject(reviewer, clock.instant(), reason);
		StadiumApplicationResponse response = StadiumApplicationResponse.from(
				applicationRepository.saveAndFlush(application));
		auditService.record(
				reviewer.getId(),
				"STADIUM_APPLICATION_REJECTED",
				"STADIUM_APPLICATION",
				application.getId(),
				StadiumApplicationStatus.PENDING.name(),
				StadiumApplicationStatus.REJECTED.name(),
				reason);
		eventPublisher.publishEvent(new StadiumApplicationDecisionEvent(
				application.getId(),
				application.getUser().getId(),
				StadiumApplicationStatus.REJECTED,
				reason));
		return response;
	}

	private StadiumApplication requirePendingApplicationForUpdate(Long applicationId) {
		StadiumApplication application = applicationRepository.findByIdForUpdate(applicationId)
				.orElseThrow(() -> new ResourceNotFoundException("Stadium application not found"));
		if (application.getStatus() != StadiumApplicationStatus.PENDING) {
			throw applicationNotPending();
		}
		return application;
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

	private List<String> legacyDocumentValues(List<CreateStadiumApplicationEvidenceRequest> evidences) {
		return evidences.stream().map(item -> {
			if (item == null || item.sourceType() == null || item.category() == null) {
				throw validationError("Evidence source type and category are required");
			}
			if (item.sourceType() == EvidenceSourceType.FILE) {
				if (item.fileId() == null) throw validationError("fileId is required for file evidence");
				return "uploaded-file:" + item.fileId();
			}
			return normalizeExternalUrl(item.externalUrl());
		}).distinct().toList();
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

	private String normalizeRequired(String value, String message, int min, int max) {
		if (value == null || value.isBlank()) {
			throw validationError(message);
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

	private BusinessException pendingApplicationExists() {
		return new BusinessException(
				"STADIUM_APPLICATION_PENDING_EXISTS",
				"A pending stadium application already exists",
				HttpStatus.CONFLICT);
	}

	private BusinessException applicationNotPending() {
		return new BusinessException(
				"STADIUM_APPLICATION_NOT_PENDING",
				"Stadium application is no longer pending",
				HttpStatus.CONFLICT);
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
