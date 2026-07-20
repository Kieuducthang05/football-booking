package com.footballbooking.field.infrastructure;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.footballbooking.field.domain.Field;
import com.footballbooking.field.domain.FieldStatus;

public interface FieldRepository extends JpaRepository<Field, Long> {

	List<Field> findAllByStadiumIdOrderByCreatedAtDesc(Long stadiumId);

	Optional<Field> findByIdAndStadiumOwnerId(Long id, Long ownerId);

	Optional<Field> findByIdAndStatus(Long id, FieldStatus status);

	boolean existsByStadiumIdAndNameIgnoreCase(Long stadiumId, String name);

	boolean existsByStadiumIdAndNameIgnoreCaseAndIdNot(Long stadiumId, String name, Long id);
}
