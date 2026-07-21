package com.footballbooking.stadium.infrastructure;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.footballbooking.stadium.domain.Stadium;
import com.footballbooking.stadium.domain.StadiumStatus;

import jakarta.persistence.LockModeType;

public interface StadiumRepository extends JpaRepository<Stadium, Long>, JpaSpecificationExecutor<Stadium> {

	List<Stadium> findAllByOwnerIdOrderByCreatedAtDesc(Long ownerId);

	Optional<Stadium> findByIdAndOwnerId(Long id, Long ownerId);

	List<Stadium> findAllByStatusOrderByCreatedAtDesc(StadiumStatus status);

	Optional<Stadium> findByIdAndStatus(Long id, StadiumStatus status);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select stadium from Stadium stadium join fetch stadium.owner where stadium.id = :id")
	Optional<Stadium> findByIdForUpdate(@Param("id") Long id);
}
