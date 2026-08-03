package com.footballbooking.owner.infrastructure;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.footballbooking.owner.domain.StadiumApplication;
import com.footballbooking.owner.domain.StadiumApplicationStatus;

import jakarta.persistence.LockModeType;

public interface StadiumApplicationRepository extends JpaRepository<StadiumApplication, Long> {

	boolean existsByUserIdAndStatus(Long userId, StadiumApplicationStatus status);

	Optional<StadiumApplication> findFirstByUserIdOrderByCreatedAtDesc(Long userId);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select application from StadiumApplication application where application.user.id = :userId and application.status = :status")
	Optional<StadiumApplication> findByUserIdAndStatusForUpdate(
			@Param("userId") Long userId,
			@Param("status") StadiumApplicationStatus status);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("""
			select application
			from StadiumApplication application
			join fetch application.user
			where application.id = :id
			""")
	Optional<StadiumApplication> findByIdForUpdate(@Param("id") Long id);

	List<StadiumApplication> findAllByOrderByCreatedAtDesc();

	List<StadiumApplication> findAllByStatusOrderByCreatedAtDesc(StadiumApplicationStatus status);
}
