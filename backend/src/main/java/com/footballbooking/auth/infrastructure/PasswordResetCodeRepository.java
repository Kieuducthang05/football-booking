package com.footballbooking.auth.infrastructure;

import java.time.Instant;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.footballbooking.auth.domain.PasswordResetCode;

import jakarta.persistence.LockModeType;

public interface PasswordResetCodeRepository extends JpaRepository<PasswordResetCode, Long> {

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	Optional<PasswordResetCode> findFirstByUserEmailAndUsedAtIsNullOrderByCreatedAtDesc(String email);

	@Modifying
	@Query("delete from PasswordResetCode code where code.user.id = :userId")
	int deleteAllForUser(@Param("userId") Long userId);

	@Modifying
	@Query("delete from PasswordResetCode code where code.expiresAt < :before")
	int deleteExpiredBefore(@Param("before") Instant before);
}
