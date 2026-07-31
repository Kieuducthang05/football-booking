package com.footballbooking.owner.infrastructure;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.footballbooking.owner.domain.EvidenceStatus;
import com.footballbooking.owner.domain.OwnerRequestEvidence;

import jakarta.persistence.LockModeType;

public interface OwnerRequestEvidenceRepository extends JpaRepository<OwnerRequestEvidence, Long> {

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select e from OwnerRequestEvidence e where e.id = :id")
	Optional<OwnerRequestEvidence> findByIdForUpdate(@Param("id") Long id);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select e from OwnerRequestEvidence e where e.id = :id and e.uploadedBy.id = :userId "
			+ "and e.status = com.footballbooking.owner.domain.EvidenceStatus.TEMPORARY "
			+ "and e.ownerRequest is null and e.stadium is null")
	Optional<OwnerRequestEvidence> findTemporaryByIdAndOwnerForUpdate(
			@Param("id") Long id, @Param("userId") Long userId);

	List<OwnerRequestEvidence> findAllByOwnerRequestIdOrderById(Long ownerRequestId);

	List<OwnerRequestEvidence> findAllByStadiumIdOrderById(Long stadiumId);

	List<OwnerRequestEvidence> findAllByStatusAndCreatedAtBefore(EvidenceStatus status, Instant before);
}
