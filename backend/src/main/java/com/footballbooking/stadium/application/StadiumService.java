package com.footballbooking.stadium.application;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.HashMap;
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
import com.footballbooking.pricing.api.OperatingHoursResponse;
import com.footballbooking.pricing.domain.FieldPrice;
import com.footballbooking.pricing.domain.FieldPriceStatus;
import com.footballbooking.pricing.infrastructure.FieldPriceRepository;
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
	private final FieldPriceRepository fieldPriceRepository;
	private final StadiumOperatingHoursRepository operatingHoursRepository;
	private final UserRepository userRepository;
	private final CurrentUserProvider currentUserProvider;
	private final CredentialNormalizer normalizer;
	private final ReviewService reviewService;

	public StadiumService(
			StadiumRepository stadiumRepository,
			PublicStadiumSearchRepository publicSearchRepository,
			FieldRepository fieldRepository,
			FieldPriceRepository fieldPriceRepository,
			StadiumOperatingHoursRepository operatingHoursRepository,
			UserRepository userRepository,
			CurrentUserProvider currentUserProvider,
			CredentialNormalizer normalizer,
			ReviewService reviewService) {
		this.stadiumRepository = stadiumRepository;
		this.publicSearchRepository = publicSearchRepository;
		this.fieldRepository = fieldRepository;
		this.fieldPriceRepository = fieldPriceRepository;
		this.operatingHoursRepository = operatingHoursRepository;
		this.userRepository = userRepository;
		this.currentUserProvider = currentUserProvider;
		this.normalizer = normalizer;
		this.reviewService = reviewService;
	}

	@Transactional
	public StadiumResponse create(CreateStadiumRequest request) {
		User owner = userRepository.findById(currentUserProvider.requireUserId())
				.filter(User::isActive)
				.orElseThrow(() -> new BusinessException(
						"INVALID_TOKEN", "Access token is invalid", HttpStatus.UNAUTHORIZED));
		StadiumStatus initialStatus = request.status() == null ? StadiumStatus.DRAFT : request.status();
		if (initialStatus != StadiumStatus.DRAFT && initialStatus != StadiumStatus.PENDING_APPROVAL) {
			throw validationError("A new stadium must be DRAFT or PENDING_APPROVAL");
		}

		Stadium stadium = Stadium.create(
				owner,
				normalizeRequired(request.name()),
				normalizeOptional(request.description()),
				normalizeRequired(request.address()),
				normalizeOptional(request.ward()),
				normalizeOptional(request.district()),
				normalizeRequired(request.city()),
				request.latitude(),
				request.longitude(),
				requirePhone(request.phone()),
				initialStatus);
		return StadiumResponse.from(stadiumRepository.saveAndFlush(stadium));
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
		List<FieldPrice> prices = fieldPriceRepository
				.findAllByFieldIdInAndStatusOrderByFieldIdAscPricePerHourAsc(
						fieldIds, FieldPriceStatus.ACTIVE);
		Map<Long, PriceRange> priceRanges = new HashMap<>();
		for (FieldPrice price : prices) {
			priceRanges.compute(price.getField().getId(), (fieldId, current) -> current == null
					? new PriceRange(price.getPricePerHour(), price.getPricePerHour())
					: current.include(price.getPricePerHour()));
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
