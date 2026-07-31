package com.footballbooking.stadium.application;

import java.math.BigDecimal;
import java.net.URI;
import java.net.URISyntaxException;
import java.time.LocalDate;
import java.time.Clock;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.footballbooking.auth.application.CredentialNormalizer;
import com.footballbooking.common.api.PageResponse;
import com.footballbooking.common.exception.BusinessException;
import com.footballbooking.common.exception.ResourceNotFoundException;
import com.footballbooking.config.security.CurrentUserProvider;
import com.footballbooking.field.domain.Field;
import com.footballbooking.field.domain.FieldStatus;
import com.footballbooking.field.domain.FieldType;
import com.footballbooking.field.infrastructure.FieldRepository;
import com.footballbooking.owner.api.CreateOwnerEvidenceRequest;
import com.footballbooking.owner.domain.EvidenceCategory;
import com.footballbooking.owner.domain.EvidenceSourceType;
import com.footballbooking.owner.domain.OwnerRequestEvidence;
import com.footballbooking.owner.infrastructure.OwnerRequestEvidenceRepository;
import com.footballbooking.pricing.api.OperatingHoursResponse;
import com.footballbooking.pricing.infrastructure.FieldSlotPriceRangeProjection;
import com.footballbooking.pricing.infrastructure.FieldSlotTemplateRepository;
import com.footballbooking.pricing.infrastructure.StadiumOperatingHoursRepository;
import com.footballbooking.review.application.ReviewService;
import com.footballbooking.stadium.api.ChangeStadiumStatusRequest;
import com.footballbooking.stadium.api.CreateStadiumRequest;
import com.footballbooking.stadium.api.PublicFieldResponse;
import com.footballbooking.stadium.api.PublicStadiumDetailResponse;
import com.footballbooking.stadium.api.PublicStadiumOwnerResponse;
import com.footballbooking.stadium.api.PublicStadiumSummaryResponse;
import com.footballbooking.stadium.api.StadiumResponse;
import com.footballbooking.stadium.api.UpsertStadiumRequest;
import com.footballbooking.stadium.domain.Stadium;
import com.footballbooking.stadium.domain.StadiumStatus;
import com.footballbooking.stadium.infrastructure.PublicStadiumSearchRepository;
import com.footballbooking.stadium.infrastructure.StadiumRepository;
import com.footballbooking.user.domain.User;
import com.footballbooking.user.infrastructure.UserRepository;

@Service
public class StadiumService {

	private static final Set<String> PUBLIC_SORT_PROPERTIES = Set.of(
			"name", "city", "district", "createdAt", "minPrice");

	private final StadiumRepository stadiumRepository;
	private final PublicStadiumSearchRepository publicSearchRepository;
	private final FieldRepository fieldRepository;
	private final FieldSlotTemplateRepository slotTemplateRepository;
	private final StadiumOperatingHoursRepository operatingHoursRepository;
	private final UserRepository userRepository;
	private final OwnerRequestEvidenceRepository evidenceRepository;
	private final CurrentUserProvider currentUserProvider;
	private final CredentialNormalizer normalizer;
	private final ReviewService reviewService;
	private final Clock clock;

	public StadiumService(
			StadiumRepository stadiumRepository,
			PublicStadiumSearchRepository publicSearchRepository,
			FieldRepository fieldRepository,
			FieldSlotTemplateRepository slotTemplateRepository,
			StadiumOperatingHoursRepository operatingHoursRepository,
			UserRepository userRepository,
			OwnerRequestEvidenceRepository evidenceRepository,
			CurrentUserProvider currentUserProvider,
			CredentialNormalizer normalizer,
			ReviewService reviewService,
			Clock clock) {
		this.stadiumRepository = stadiumRepository;
		this.publicSearchRepository = publicSearchRepository;
		this.fieldRepository = fieldRepository;
		this.slotTemplateRepository = slotTemplateRepository;
		this.operatingHoursRepository = operatingHoursRepository;
		this.userRepository = userRepository;
		this.evidenceRepository = evidenceRepository;
		this.currentUserProvider = currentUserProvider;
		this.normalizer = normalizer;
		this.reviewService = reviewService;
		this.clock = clock;
	}

	@Transactional
	public StadiumResponse create(CreateStadiumRequest request) {
		User owner = userRepository.findById(currentUserProvider.requireUserId())
				.filter(User::isActive)
				.orElseThrow(() -> new BusinessException(
						"INVALID_TOKEN", "Access token is invalid", HttpStatus.UNAUTHORIZED));
		String businessName = normalizeRequired(request.businessName());
		String contactPhone = requirePhone(request.contactPhone());
		String representativeName = normalizeRequired(request.representativeName());
		String contactEmail = normalizer.email(request.contactEmail());
		String googleMapsUrl = normalizeMapsUrl(request.googleMapsUrl());
		List<CreateOwnerEvidenceRequest> evidenceRequests = new ArrayList<>();
		if (request.evidences() != null) evidenceRequests.addAll(request.evidences());
		for (String document : request.verificationDocuments()) {
			evidenceRequests.add(new CreateOwnerEvidenceRequest(
					EvidenceSourceType.LINK, EvidenceCategory.OTHER, null, null, document));
		}
		if (evidenceRequests.isEmpty() || evidenceRequests.size() > 10) {
			throw validationError("Between 1 and 10 evidences are required");
		}

		Stadium stadium = Stadium.submitForApproval(
				owner,
				businessName,
				normalizeOptional(request.businessDescription()),
				normalizeRequired(request.addressLine()),
				normalizeOptional(request.ward()),
				normalizeOptional(request.district()),
				normalizeRequired(request.city()),
				contactPhone,
				representativeName,
				contactEmail,
				googleMapsUrl,
				normalizeOptional(request.locationNote()),
				legacyDocumentValues(evidenceRequests));
		Stadium saved = stadiumRepository.saveAndFlush(stadium);
		attachEvidences(saved, owner, evidenceRequests);
		return StadiumResponse.from(stadiumRepository.saveAndFlush(saved));
	}

	private void attachEvidences(
			Stadium stadium,
			User owner,
			List<CreateOwnerEvidenceRequest> evidenceRequests) {
		HashSet<String> unique = new HashSet<>();
		for (CreateOwnerEvidenceRequest item : evidenceRequests) {
			if (item == null || item.sourceType() == null || item.category() == null) {
				throw validationError("Evidence source type and category are required");
			}
			OwnerRequestEvidence evidence;
			if (item.sourceType() == EvidenceSourceType.FILE) {
				if (item.fileId() == null) throw validationError("fileId is required for file evidence");
				evidence = evidenceRepository
						.findTemporaryByIdAndOwnerForUpdate(item.fileId(), owner.getId())
						.orElseThrow(() -> validationError("Evidence file is invalid or already attached"));
				if (!unique.add("file:" + evidence.getId())) {
					throw validationError("Duplicate evidence is not allowed");
				}
			}
			else {
				String url = normalizeExternalUrl(item.externalUrl());
				if (!unique.add("url:" + url)) throw validationError("Duplicate evidence is not allowed");
				evidence = OwnerRequestEvidence.link(
						owner, item.category(), normalizeOptional(item.title()), url);
			}
			evidence.attachTo(stadium, clock.instant());
			stadium.addEvidence(evidenceRepository.save(evidence));
		}
	}

	private List<String> legacyDocumentValues(List<CreateOwnerEvidenceRequest> evidences) {
		return evidences.stream().map(item -> item.sourceType() == EvidenceSourceType.LINK
				? item.externalUrl().trim() : "uploaded-file:" + item.fileId()).distinct().toList();
	}

	private String normalizeMapsUrl(String value) {
		try {
			URI uri = new URI(value.trim());
			String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
			if (!"https".equalsIgnoreCase(uri.getScheme())
					|| !(host.equals("maps.app.goo.gl") || host.equals("maps.google.com") || host.equals("www.google.com"))
					|| uri.getUserInfo() != null) {
				throw validationError("Google Maps URL is invalid");
			}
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

	@Transactional(readOnly = true)
	public List<StadiumResponse> listMine() {
		return stadiumRepository.findAllByOwnerIdOrderByCreatedAtDesc(currentUserProvider.requireUserId())
				.stream()
				.map(StadiumResponse::from)
				.toList();
	}

	@Transactional(readOnly = true)
	public StadiumResponse getMine(Long stadiumId) {
		return StadiumResponse.from(requireOwnedStadium(stadiumId));
	}

	@Transactional
	public StadiumResponse update(Long stadiumId, UpsertStadiumRequest request) {
		Stadium stadium = requireOwnedStadium(stadiumId);
		stadium.updateDetails(
				normalizeRequired(request.name()),
				normalizeOptional(request.description()),
				normalizeRequired(request.address()),
				normalizeOptional(request.ward()),
				request.district() == null
						? stadium.getDistrict()
						: normalizeOptional(request.district()),
				normalizeRequired(request.city()),
				request.latitude(),
				request.longitude(),
				requirePhone(request.phone()));
		return StadiumResponse.from(stadiumRepository.saveAndFlush(stadium));
	}

	@Transactional
	public StadiumResponse changeStatus(Long stadiumId, ChangeStadiumStatusRequest request) {
		Stadium stadium = requireOwnedStadium(stadiumId);
		if (!isOwnerTransitionAllowed(stadium.getStatus(), request.status())) {
			throw new BusinessException(
					"STADIUM_STATUS_TRANSITION_NOT_ALLOWED",
					"Owner is not allowed to perform this stadium status transition",
					HttpStatus.CONFLICT);
		}
		stadium.changeStatus(request.status());
		return StadiumResponse.from(stadiumRepository.saveAndFlush(stadium));
	}

	@Transactional
	public void deactivate(Long stadiumId) {
		Stadium stadium = requireOwnedStadium(stadiumId);
		stadium.deactivate();
		stadiumRepository.saveAndFlush(stadium);
	}

	@Transactional(readOnly = true)
	public PageResponse<PublicStadiumSummaryResponse> searchPublic(
			String keyword,
			String city,
			String district,
			FieldType fieldType,
			BigDecimal minPrice,
			BigDecimal maxPrice,
			LocalDate date,
			int page,
			int size,
			String sort) {
		validateSearchParameters(minPrice, maxPrice, page, size);
		SortSelection sortSelection = parseSort(sort);
		PublicStadiumSearchCriteria criteria = new PublicStadiumSearchCriteria(
				normalizeFilter(keyword, 200, "keyword"),
				normalizeFilter(city, 100, "city"),
				normalizeFilter(district, 100, "district"),
				fieldType,
				minPrice,
				maxPrice,
				date,
				page,
				size,
				sortSelection.property(),
				sortSelection.ascending());
		PublicStadiumSearchRepository.SearchResult result = publicSearchRepository.search(criteria);
		return PageResponse.of(result.content(), page, size, result.totalElements());
	}

	@Transactional(readOnly = true)
	public PublicStadiumDetailResponse getPublic(Long stadiumId) {
		Stadium stadium = requirePublicStadium(stadiumId);
		List<PublicFieldResponse> fields = loadPublicFields(stadiumId);
		List<OperatingHoursResponse> operatingHours = operatingHoursRepository
				.findAllByStadiumIdOrderByDayOfWeek(stadiumId)
				.stream()
				.sorted(Comparator.comparingInt(item -> item.getDayOfWeek().getValue()))
				.map(OperatingHoursResponse::from)
				.toList();
		BigDecimal minPrice = fields.stream()
				.map(PublicFieldResponse::minPrice)
				.filter(price -> price != null)
				.min(BigDecimal::compareTo)
				.orElse(null);
		BigDecimal maxPrice = fields.stream()
				.map(PublicFieldResponse::maxPrice)
				.filter(price -> price != null)
				.max(BigDecimal::compareTo)
				.orElse(null);
		ReviewService.RatingSummary ratingSummary = reviewService.getPublicRatingSummary(stadiumId);

		return new PublicStadiumDetailResponse(
				stadium.getId(),
				stadium.getName(),
				PublicStadiumOwnerResponse.from(stadium.getOwner()),
				stadium.getDescription(),
				stadium.getAddress(),
				stadium.getWard(),
				stadium.getDistrict(),
				stadium.getCity(),
				stadium.getLatitude(),
				stadium.getLongitude(),
				stadium.getPhone(),
				List.of(),
				operatingHours,
				fields,
				minPrice,
				maxPrice,
				ratingSummary.averageRating(),
				ratingSummary.reviewCount());
	}

	@Transactional(readOnly = true)
	public List<PublicFieldResponse> listPublicFields(Long stadiumId) {
		requirePublicStadium(stadiumId);
		return loadPublicFields(stadiumId);
	}

	private Stadium requireOwnedStadium(Long stadiumId) {
		return stadiumRepository.findByIdAndOwnerId(stadiumId, currentUserProvider.requireUserId())
				.orElseThrow(() -> new ResourceNotFoundException("Stadium not found"));
	}

	private Stadium requirePublicStadium(Long stadiumId) {
		return stadiumRepository.findByIdAndStatus(stadiumId, StadiumStatus.ACTIVE)
				.orElseThrow(() -> new ResourceNotFoundException("Stadium not found"));
	}

	private List<PublicFieldResponse> loadPublicFields(Long stadiumId) {
		List<Field> fields = fieldRepository.findAllByStadiumIdAndStatusOrderByCreatedAtAsc(
				stadiumId, FieldStatus.ACTIVE);
		if (fields.isEmpty()) {
			return List.of();
		}
		List<Long> fieldIds = fields.stream().map(Field::getId).toList();
		LocalDate today = LocalDate.now(clock);
		Map<Long, PriceRange> priceRanges = new HashMap<>();
		for (FieldSlotPriceRangeProjection fixedRange
				: slotTemplateRepository.findPublishedPriceRanges(fieldIds, today)) {
			priceRanges.put(
					fixedRange.getFieldId(),
					new PriceRange(fixedRange.getMinPrice(), fixedRange.getMaxPrice()));
		}
		return fields.stream()
				.map(field -> {
					PriceRange range = priceRanges.get(field.getId());
					return PublicFieldResponse.from(
							field,
							range == null ? null : range.minimum(),
							range == null ? null : range.maximum());
				})
				.toList();
	}

	private void validateSearchParameters(BigDecimal minPrice, BigDecimal maxPrice, int page, int size) {
		if (minPrice != null && minPrice.signum() < 0) {
			throw validationError("minPrice must be greater than or equal to zero");
		}
		if (maxPrice != null && maxPrice.signum() < 0) {
			throw validationError("maxPrice must be greater than or equal to zero");
		}
		if (minPrice != null && maxPrice != null && minPrice.compareTo(maxPrice) > 0) {
			throw validationError("minPrice must be less than or equal to maxPrice");
		}
		if (page < 0) {
			throw validationError("page must be greater than or equal to zero");
		}
		if (size < 1 || size > 100) {
			throw validationError("size must be between 1 and 100");
		}
		if (page > Integer.MAX_VALUE / size) {
			throw validationError("page is too large");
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

	private SortSelection parseSort(String sort) {
		String[] parts = sort == null ? new String[0] : sort.trim().split(",", -1);
		if (parts.length < 1 || parts.length > 2 || !PUBLIC_SORT_PROPERTIES.contains(parts[0])) {
			throw validationError("Unsupported sort property");
		}
		String direction = parts.length == 1 ? "asc" : parts[1].trim().toLowerCase(Locale.ROOT);
		if (!direction.equals("asc") && !direction.equals("desc")) {
			throw validationError("Sort direction must be asc or desc");
		}
		return new SortSelection(parts[0], direction.equals("asc"));
	}

	private String requirePhone(String phone) {
		String normalized = normalizer.phone(phone);
		if (normalized == null) {
			throw validationError("Phone is required");
		}
		return normalized;
	}

	private String normalizeRequired(String value) {
		return value.trim().replaceAll("\\s+", " ");
	}

	private String normalizeOptional(String value) {
		if (value == null || value.isBlank()) {
			return null;
		}
		return value.trim().replaceAll("\\s+", " ");
	}

	private boolean isOwnerTransitionAllowed(StadiumStatus current, StadiumStatus target) {
		if (current == target) {
			return true;
		}
		return switch (current) {
			case DRAFT -> target == StadiumStatus.PENDING_APPROVAL;
			case PENDING_APPROVAL -> target == StadiumStatus.DRAFT;
			case ACTIVE -> target == StadiumStatus.INACTIVE;
			case INACTIVE -> target == StadiumStatus.PENDING_APPROVAL;
			case REJECTED -> target == StadiumStatus.DRAFT;
		};
	}

	private BusinessException validationError(String message) {
		return new BusinessException("VALIDATION_ERROR", message, HttpStatus.BAD_REQUEST);
	}

	private record SortSelection(String property, boolean ascending) {
	}

	private record PriceRange(BigDecimal minimum, BigDecimal maximum) {
		PriceRange include(BigDecimal price) {
			return new PriceRange(minimum.min(price), maximum.max(price));
		}
	}
}
