package com.footballbooking.owner.infrastructure;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.footballbooking.owner.domain.StadiumApplicationEvidence;

import jakarta.persistence.LockModeType;

public interface StadiumApplicationEvidenceRepository extends JpaRepository<StadiumApplicationEvidence, Long> {

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select e from StadiumApplicationEvidence e where e.id = :id and e.uploadedBy.id = :userId "
			+ "and e.status = com.footballbooking.owner.domain.EvidenceStatus.TEMPORARY "
			+ "and e.application is null and e.stadium is null")
	Optional<StadiumApplicationEvidence> findTemporaryByIdAndOwnerForUpdate(
			@Param("id") Long id, @Param("userId") Long userId);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("""
			select e from StadiumApplicationEvidence e
			where e.status = com.footballbooking.owner.domain.EvidenceStatus.TEMPORARY
			  and e.application is null and e.stadium is null
			  and e.createdAt < :before
			order by e.createdAt, e.id
			""")
	List<StadiumApplicationEvidence> findExpiredTemporaryForUpdate(
			@Param("before") Instant before, Pageable pageable);
}
