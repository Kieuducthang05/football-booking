package com.footballbooking.owner.infrastructure;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.footballbooking.owner.domain.OwnerRequest;
import com.footballbooking.owner.domain.OwnerRequestStatus;

import jakarta.persistence.LockModeType;

public interface OwnerRequestRepository extends JpaRepository<OwnerRequest, Long> {

	boolean existsByUserIdAndStatus(Long userId, OwnerRequestStatus status);

	Optional<OwnerRequest> findFirstByUserIdOrderByCreatedAtDesc(Long userId);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select request from OwnerRequest request where request.user.id = :userId and request.status = :status")
	Optional<OwnerRequest> findByUserIdAndStatusForUpdate(
			@Param("userId") Long userId,
			@Param("status") OwnerRequestStatus status);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("""
			select request
			from OwnerRequest request
			join fetch request.user
			where request.id = :id
			""")
	Optional<OwnerRequest> findByIdForUpdate(@Param("id") Long id);

	List<OwnerRequest> findAllByOrderByCreatedAtDesc();

	List<OwnerRequest> findAllByStatusOrderByCreatedAtDesc(OwnerRequestStatus status);
}
