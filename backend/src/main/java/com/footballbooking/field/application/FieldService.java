package com.footballbooking.field.application;

import java.util.List;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.footballbooking.common.exception.BusinessException;
import com.footballbooking.common.exception.ResourceNotFoundException;
import com.footballbooking.config.security.CurrentUserProvider;
import com.footballbooking.field.api.ChangeFieldStatusRequest;
import com.footballbooking.field.api.FieldResponse;
import com.footballbooking.field.api.UpsertFieldRequest;
import com.footballbooking.field.domain.Field;
import com.footballbooking.field.infrastructure.FieldRepository;
import com.footballbooking.stadium.domain.Stadium;
import com.footballbooking.stadium.infrastructure.StadiumRepository;

@Service
public class FieldService {

	private final FieldRepository fieldRepository;
	private final StadiumRepository stadiumRepository;
	private final CurrentUserProvider currentUserProvider;

	public FieldService(
			FieldRepository fieldRepository,
			StadiumRepository stadiumRepository,
			CurrentUserProvider currentUserProvider) {
		this.fieldRepository = fieldRepository;
		this.stadiumRepository = stadiumRepository;
		this.currentUserProvider = currentUserProvider;
	}

	@Transactional
	public FieldResponse create(Long stadiumId, UpsertFieldRequest request) {
		Stadium stadium = requireOwnedStadium(stadiumId);
		String name = normalizeRequired(request.name());
		ensureUniqueName(stadiumId, name, null);
		Field field = Field.create(
				stadium,
				name,
				request.fieldType(),
				normalizeOptional(request.surfaceType()),
				request.capacity(),
				normalizeOptional(request.description()));
		return save(field);
	}

	@Transactional(readOnly = true)
	public List<FieldResponse> list(Long stadiumId) {
		requireOwnedStadium(stadiumId);
		return fieldRepository.findAllByStadiumIdOrderByCreatedAtDesc(stadiumId)
				.stream()
				.map(FieldResponse::from)
				.toList();
	}

	@Transactional
	public FieldResponse update(Long fieldId, UpsertFieldRequest request) {
		Field field = requireOwnedField(fieldId);
		String name = normalizeRequired(request.name());
		ensureUniqueName(field.getStadium().getId(), name, fieldId);
		field.updateDetails(
				name,
				request.fieldType(),
				normalizeOptional(request.surfaceType()),
				request.capacity(),
				normalizeOptional(request.description()));
		return save(field);
	}

	@Transactional
	public FieldResponse changeStatus(Long fieldId, ChangeFieldStatusRequest request) {
		Field field = requireOwnedField(fieldId);
		field.changeStatus(request.status());
		return FieldResponse.from(fieldRepository.saveAndFlush(field));
	}

	@Transactional
	public void deactivate(Long fieldId) {
		Field field = requireOwnedField(fieldId);
		field.deactivate();
		fieldRepository.saveAndFlush(field);
	}

	private Stadium requireOwnedStadium(Long stadiumId) {
		return stadiumRepository.findByIdAndOwnerId(stadiumId, currentUserProvider.requireUserId())
				.orElseThrow(() -> new ResourceNotFoundException("Stadium not found"));
	}

	private Field requireOwnedField(Long fieldId) {
		return fieldRepository.findByIdAndStadiumOwnerId(fieldId, currentUserProvider.requireUserId())
				.orElseThrow(() -> new ResourceNotFoundException("Field not found"));
	}

	private void ensureUniqueName(Long stadiumId, String name, Long excludedId) {
		boolean exists = excludedId == null
				? fieldRepository.existsByStadiumIdAndNameIgnoreCase(stadiumId, name)
				: fieldRepository.existsByStadiumIdAndNameIgnoreCaseAndIdNot(stadiumId, name, excludedId);
		if (exists) {
			throw duplicateName();
		}
	}

	private FieldResponse save(Field field) {
		try {
			return FieldResponse.from(fieldRepository.saveAndFlush(field));
		}
		catch (DataIntegrityViolationException exception) {
			throw duplicateName();
		}
	}

	private BusinessException duplicateName() {
		return new BusinessException(
				"FIELD_NAME_ALREADY_EXISTS",
				"A field with this name already exists in the stadium",
				HttpStatus.CONFLICT);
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
}
