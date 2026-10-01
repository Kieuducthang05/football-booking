package com.footballbooking.auth.infrastructure;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.footballbooking.auth.domain.RefreshToken;

import jakarta.persistence.LockModeType;

public interface RefreshTokenRepository extends JpaRepository<RefreshToken, Long> {

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select token from RefreshToken token join fetch token.user where token.tokenHash = :tokenHash")
	Optional<RefreshToken> findByTokenHashForUpdate(@Param("tokenHash") String tokenHash);

	@Modifying
	@Query("""
			update RefreshToken token
			set token.revokedAt = coalesce(token.revokedAt, :now)
			where token.familyId = :familyId and token.revokedAt is null
			""")
	int revokeFamily(@Param("familyId") UUID familyId, @Param("now") Instant now);

	@Modifying
	@Query("""
			update RefreshToken token
			set token.revokedAt = coalesce(token.revokedAt, :now)
			where token.user.id = :userId and token.revokedAt is null
			""")
	int revokeAllForUser(@Param("userId") Long userId, @Param("now") Instant now);

	@Modifying
	@Query(value = """
			update refresh_tokens
			set replaced_by_token_id = null
			where replaced_by_token_id in (
				select id from refresh_tokens where expires_at < :before
			)
			""", nativeQuery = true)
	int clearReplacementReferencesToExpiredBefore(@Param("before") Instant before);

	@Modifying
	@Query("delete from RefreshToken token where token.expiresAt < :before")
	int deleteExpiredBefore(@Param("before") Instant before);
}
