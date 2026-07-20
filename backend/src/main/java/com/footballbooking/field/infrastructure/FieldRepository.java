package com.footballbooking.field.infrastructure;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

import com.footballbooking.field.domain.Field;
import com.footballbooking.field.domain.FieldStatus;

public interface FieldRepository extends JpaRepository<Field, Long> {

	List<Field> findAllByStadiumIdOrderByCreatedAtDesc(Long stadiumId);

	List<Field> findAllByStadiumIdAndStatusOrderByCreatedAtAsc(Long stadiumId, FieldStatus status);

	Optional<Field> findByIdAndStadiumOwnerId(Long id, Long ownerId);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select field from Field field where field.id = :id and field.stadium.owner.id = :ownerId")
	Optional<Field> findOwnedByIdForUpdate(@Param("id") Long id, @Param("ownerId") Long ownerId);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select field from Field field where field.id = :id")
	Optional<Field> findByIdForUpdate(@Param("id") Long id);

	Optional<Field> findByIdAndStatus(Long id, FieldStatus status);

	boolean existsByStadiumIdAndNameIgnoreCase(Long stadiumId, String name);

	boolean existsByStadiumIdAndNameIgnoreCaseAndIdNot(Long stadiumId, String name, Long id);
}
