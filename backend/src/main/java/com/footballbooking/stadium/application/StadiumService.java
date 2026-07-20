package com.footballbooking.stadium.application;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.footballbooking.auth.application.CredentialNormalizer;
import com.footballbooking.common.exception.BusinessException;
import com.footballbooking.common.exception.ResourceNotFoundException;
import com.footballbooking.config.security.CurrentUserProvider;
import com.footballbooking.stadium.api.ChangeStadiumStatusRequest;
import com.footballbooking.stadium.api.CreateStadiumRequest;
import com.footballbooking.stadium.api.StadiumResponse;
import com.footballbooking.stadium.api.UpsertStadiumRequest;
import com.footballbooking.stadium.domain.Stadium;
import com.footballbooking.stadium.domain.StadiumStatus;
import com.footballbooking.stadium.infrastructure.StadiumRepository;
import com.footballbooking.user.domain.User;
import com.footballbooking.user.infrastructure.UserRepository;

@Service
public class StadiumService {

	private final StadiumRepository stadiumRepository;
	private final UserRepository userRepository;
	private final CurrentUserProvider currentUserProvider;
	private final CredentialNormalizer normalizer;

	public StadiumService(
			StadiumRepository stadiumRepository,
			UserRepository userRepository,
			CurrentUserProvider currentUserProvider,
			CredentialNormalizer normalizer) {
		this.stadiumRepository = stadiumRepository;
		this.userRepository = userRepository;
		this.currentUserProvider = currentUserProvider;
		this.normalizer = normalizer;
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
				normalizeRequired(request.district()),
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
				normalizeRequired(request.district()),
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
	public List<StadiumResponse> listPublic() {
		return stadiumRepository.findAllByStatusOrderByCreatedAtDesc(StadiumStatus.ACTIVE)
				.stream()
				.map(StadiumResponse::from)
				.toList();
	}

	@Transactional(readOnly = true)
	public StadiumResponse getPublic(Long stadiumId) {
		return stadiumRepository.findByIdAndStatus(stadiumId, StadiumStatus.ACTIVE)
				.map(StadiumResponse::from)
				.orElseThrow(() -> new ResourceNotFoundException("Stadium not found"));
	}

	private Stadium requireOwnedStadium(Long stadiumId) {
		return stadiumRepository.findByIdAndOwnerId(stadiumId, currentUserProvider.requireUserId())
				.orElseThrow(() -> new ResourceNotFoundException("Stadium not found"));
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
}
