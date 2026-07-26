package com.footballbooking.auth.infrastructure;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.footballbooking.auth.domain.IdentityProvider;
import com.footballbooking.auth.domain.UserIdentity;

public interface UserIdentityRepository extends JpaRepository<UserIdentity, Long> {

	@Query("""
			select identity from UserIdentity identity
			join fetch identity.user
			where identity.provider = :provider and identity.providerSubject = :subject
			""")
	Optional<UserIdentity> findWithUser(
			@Param("provider") IdentityProvider provider,
			@Param("subject") String subject);

	boolean existsByUserIdAndProvider(Long userId, IdentityProvider provider);
}
